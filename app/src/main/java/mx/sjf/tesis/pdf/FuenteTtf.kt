package mx.sjf.tesis.pdf

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/**
 * Fuente TrueType para incrustar en el PDF: lee anchos e interletraje, y
 * produce una copia con solo los glifos que el documento usa. Así el PDF se ve
 * igual en cualquier lector y cada fuente le agrega unos cuantos KB, no la
 * fuente completa.
 *
 * Los archivos los prepara scripts/fuentes_pdf.py: 1000 unidades por em, sin
 * instrucciones y con una sola tabla de caracteres (Unicode, formato 4).
 */
class FuenteTtf(private val datos: ByteArray) {

    private class Tabla(val inicio: Int, val largo: Int)

    private val tablas: Map<String, Tabla> = (0 until u16(4)).associate { i ->
        val r = 12 + i * 16
        String(datos, r, 4, Charsets.US_ASCII) to Tabla(u32(r + 8), u32(r + 12))
    }

    /** Glifo de cada código WinAnsi (0 = no existe). */
    private val glifos = IntArray(256) { codigo -> WinAnsi.unicode(codigo)?.let(::glifoDe) ?: 0 }

    /** Ancho de cada código WinAnsi, en milésimas de em. */
    val anchos: IntArray = run {
        val medidas = u16(tabla("hhea") + 34)
        val hmtx = tabla("hmtx")
        IntArray(256) { c -> if (glifos[c] == 0) 0 else u16(hmtx + 4 * minOf(glifos[c], medidas - 1)) }
    }

    val ascendente = s16(tabla("hhea") + 4)
    val descendente = s16(tabla("hhea") + 6)
    val alturaMayusculas by lazy { s16(tabla("OS/2") + 88) }   // la copia reducida no trae esta tabla
    val caja = List(4) { s16(tabla("head") + 36 + it * 2) }

    /** Ajuste entre dos códigos (izquierdo · 256 + derecho), en milésimas; null si la fuente no trae. */
    private val pares: ShortArray? = tablas["kern"]?.let { t ->
        val codigosDe = (32..255).filter { glifos[it] != 0 }.groupBy { glifos[it] }
        ShortArray(65_536).also { a ->
            val n = u16(t.inicio + 10)
            for (i in 0 until n) {
                val p = t.inicio + 18 + i * 6
                val v = s16(p + 4).toShort()
                for (izq in codigosDe[u16(p)].orEmpty()) for (der in codigosDe[u16(p + 2)].orEmpty()) a[izq * 256 + der] = v
            }
        }
    }

    val tieneInterletraje get() = pares != null

    fun interletraje(izq: Byte, der: Byte): Int =
        pares?.get((izq.toInt() and 0xFF) * 256 + (der.toInt() and 0xFF))?.toInt() ?: 0

    /**
     * Copia de la fuente donde solo tienen contorno los glifos de [usados]
     * (códigos WinAnsi). Los números de glifo no cambian, así que las demás
     * tablas siguen siendo válidas.
     */
    fun subconjunto(usados: BooleanArray): ByteArray {
        val largo = u16(tabla("head") + 50) == 1
        val total = u16(tabla("maxp") + 4)
        val loca = tabla("loca")
        val glyf = tabla("glyf")
        fun desde(g: Int) = if (largo) u32(loca + 4 * g) else 2 * u16(loca + 2 * g)

        val quedan = sortedSetOf(0)
        val pendientes = ArrayDeque(usados.indices.filter { usados[it] }.map { glifos[it] })
        while (pendientes.isNotEmpty()) {
            val g = pendientes.removeFirst()
            if (g != 0 && !quedan.add(g)) continue
            // Un glifo compuesto («á» = «a» + acento) necesita también sus partes.
            if (desde(g + 1) > desde(g)) pendientes += partes(glyf + desde(g))
        }

        val contornos = ByteArrayOutputStream()
        val nuevaLoca = ByteArrayOutputStream()
        val salidaLoca = DataOutputStream(nuevaLoca)
        for (g in 0 until total) {
            salidaLoca.writeInt(contornos.size())
            if (g in quedan) {
                contornos.write(datos, glyf + desde(g), desde(g + 1) - desde(g))
                while (contornos.size() % 4 != 0) contornos.write(0)
            }
        }
        salidaLoca.writeInt(contornos.size())

        val head = copia("head")
        head[50] = 0; head[51] = 1                       // índices de 32 bits en «loca»
        for (i in 8..11) head[i] = 0                     // la suma de control se calcula al final
        return armar(
            sortedMapOf(
                "cmap" to copia("cmap"), "glyf" to contornos.toByteArray(), "head" to head,
                "hhea" to copia("hhea"), "hmtx" to copia("hmtx"), "loca" to nuevaLoca.toByteArray(), "maxp" to copia("maxp")
            )
        )
    }

    /** Glifos que componen al que empieza en [p]; vacío si tiene contorno propio. */
    private fun partes(p: Int): List<Int> {
        if (s16(p) >= 0) return emptyList()
        val salida = mutableListOf<Int>()
        var q = p + 10
        do {
            val banderas = u16(q)
            salida += u16(q + 2)
            q += 4 + (if (banderas and 0x0001 != 0) 4 else 2) + when {
                banderas and 0x0008 != 0 -> 2            // escala única
                banderas and 0x0040 != 0 -> 4            // escala en x y en y
                banderas and 0x0080 != 0 -> 8            // matriz de 2 × 2
                else -> 0
            }
        } while (banderas and 0x0020 != 0)
        return salida
    }

    private fun armar(partes: Map<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val d = DataOutputStream(bytes)
        val potencia = Integer.highestOneBit(partes.size)
        d.writeInt(0x00010000)
        d.writeShort(partes.size); d.writeShort(potencia * 16)
        d.writeShort(Integer.numberOfTrailingZeros(potencia)); d.writeShort((partes.size - potencia) * 16)
        var inicio = 12 + partes.size * 16
        var inicioHead = 0
        for ((nombre, b) in partes) {
            if (nombre == "head") inicioHead = inicio
            d.writeBytes(nombre); d.writeInt(suma(b)); d.writeInt(inicio); d.writeInt(b.size)
            inicio += (b.size + 3) / 4 * 4
        }
        for (b in partes.values) { d.write(b); repeat((4 - b.size % 4) % 4) { d.write(0) } }
        val salida = bytes.toByteArray()
        val ajuste = 0xB1B0AFBA.toInt() - suma(salida)
        for (i in 0..3) salida[inicioHead + 8 + i] = (ajuste ushr (24 - 8 * i)).toByte()
        return salida
    }

    private fun suma(b: ByteArray): Int {
        var s = 0
        for (i in b.indices) s += (b[i].toInt() and 0xFF) shl (24 - 8 * (i % 4))
        return s
    }

    /** Búsqueda en la tabla de caracteres (formato 4: tramos de códigos consecutivos). */
    private fun glifoDe(c: Char): Int {
        val sub = tabla("cmap").let { it + u32(it + 8) }
        check(u16(sub) == 4) { "Tabla de caracteres no admitida" }
        val doble = u16(sub + 6)
        val fines = sub + 14
        val inicios = fines + doble + 2
        for (i in 0 until doble step 2) {
            if (c.code > u16(fines + i)) continue
            if (c.code < u16(inicios + i)) return 0
            val delta = u16(inicios + doble + i)
            val dir = inicios + 2 * doble + i
            val salto = u16(dir)
            if (salto == 0) return (c.code + delta) and 0xFFFF
            val g = u16(dir + salto + 2 * (c.code - u16(inicios + i)))
            return if (g == 0) 0 else (g + delta) and 0xFFFF
        }
        return 0
    }

    private fun tabla(nombre: String) = tablas.getValue(nombre).inicio
    private fun copia(nombre: String) = tablas.getValue(nombre).let { datos.copyOfRange(it.inicio, it.inicio + it.largo) }
    private fun u16(p: Int) = ((datos[p].toInt() and 0xFF) shl 8) or (datos[p + 1].toInt() and 0xFF)
    private fun s16(p: Int) = u16(p).toShort().toInt()
    private fun u32(p: Int) = (u16(p) shl 16) or u16(p + 2)
}
