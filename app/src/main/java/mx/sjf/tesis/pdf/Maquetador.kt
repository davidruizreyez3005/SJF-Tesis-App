package mx.sjf.tesis.pdf

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.IdentityHashMap

/** Un fragmento de texto con su fuente y, si difiere del párrafo, su color. */
data class Tramo(val texto: String, val fuente: PdfFont = PdfFont.SERIF, val tono: Tono? = null)

enum class Alineacion { JUSTIFICADA, IZQUIERDA, CENTRADA, DERECHA }

/** Bloques de contenido que el [Maquetador] acomoda en páginas. */
sealed class Bloque {
    /**
     * Párrafo con uno o más [tramos]. Los saltos «\n» dentro del texto fuerzan
     * cambio de línea. [conSiguiente] evita que quede solo al pie de página
     * (títulos). [ancla] permite apuntarle desde el índice; [marcador] lo
     * agrega al índice lateral del lector de PDF.
     */
    data class Parrafo(
        val tramos: List<Tramo>,
        val tamano: Float = 10f,
        val interlineado: Float = tamano * 1.45f,
        val alineacion: Alineacion = Alineacion.JUSTIFICADA,
        val antes: Float = 0f,
        val despues: Float = 6f,
        val sangria: Float = 0f,
        val sangriaPrimera: Float = 0f,
        val tono: Tono = Tono.TEXTO,
        /** Dibuja el párrafo sobre un recuadro de relleno. */
        val recuadro: Boolean = false,
        val conSiguiente: Boolean = false,
        val ancla: String? = null,
        val marcador: Marca? = null,
        /** Dirección web que se abre al tocar el párrafo. */
        val url: String? = null
    ) : Bloque()

    /** Encabezado de la primera página: la marca de la app y, a la derecha, [detalle]. */
    data class Cabezal(val detalle: String) : Bloque()

    /**
     * Qué documento es, como en la app: una etiqueta con el tipo (dorada si es
     * jurisprudencia, que es la que obliga) y su clave o registro.
     */
    data class Tipo(
        val etiqueta: String,
        val clave: String,
        val obligatoria: Boolean = false,
        val ancla: String? = null,
        val marcador: Marca? = null
    ) : Bloque()

    /** Fila de ficha: etiqueta a la izquierda (columna fija) y valor que puede ocupar varias líneas. */
    data class Fila(
        val etiqueta: String,
        val valor: String,
        val anchoEtiqueta: Float = 112f,
        val tamano: Float = 9.5f,
        val despues: Float = 2.5f
    ) : Bloque()

    /** Línea horizontal. */
    data class Regla(val antes: Float = 4f, val despues: Float = 10f) : Bloque()

    data class Espacio(val alto: Float) : Bloque()

    data object SaltoDePagina : Bloque()

    /** Renglón del índice: texto y número de página sobre una línea, con vínculo a [ancla]. */
    data class EntradaIndice(
        val texto: String,
        val ancla: String,
        val nivel: Int = 0,
        val tamano: Float = 10f,
        val fuente: PdfFont = PdfFont.SERIF
    ) : Bloque()
}

/** Entrada del índice lateral: [nivel] 0 = sección; 1 = subsección de la última sección. */
data class Marca(val titulo: String, val nivel: Int = 0)

/** Formato de página y textos fijos de encabezado y pie. */
data class Formato(
    val ancho: Float = 612f,           // carta: 8.5 × 11 in
    val alto: Float = 792f,
    val margenLateral: Float = 74f,
    val margenSuperior: Float = 72f,
    val margenInferior: Float = 68f,
    /** Encabezado corrido (a partir de la página 2): izquierda y derecha. */
    val encabezadoIzq: String = "",
    val encabezadoDer: String = "",
    /** Pie: texto fijo a la izquierda; a la derecha va «Página X de Y». */
    val pie: String = ""
) {
    val anchoUtil get() = ancho - 2 * margenLateral
}

/**
 * Motor de maquetación: corta párrafos en líneas con anchos exactos de las
 * fuentes, justifica con espaciado de palabras (un solo operador por línea),
 * pagina línea por línea evitando líneas huérfanas y viudas, mantiene los
 * títulos con su texto, y escribe el PDF en flujo con [PdfWriter].
 *
 * Todo se calcula antes de dibujar, por eso el índice y «Página X de Y» salen
 * exactos en una sola escritura.
 */
class Maquetador(private val formato: Formato) {

    // ── Resultado de la maquetación ──

    private class Segmento(val fuente: PdfFont, val bytes: ByteArray, val tono: Tono? = null)

    private class Linea(val segmentos: List<Segmento>, val tamano: Float, val ancho: Float, val espacios: Int, val forzada: Boolean)

    private sealed class Pieza {
        class Texto(val segmentos: List<Segmento>, val tamano: Float, val x: Float, val base: Float, val tw: Float, val tono: Tono) : Pieza()
        class Raya(val x1: Float, val x2: Float, val y: Float) : Pieza()
        class Recuadro(val x: Float, val y: Float, val ancho: Float, val alto: Float, val radio: Float, val tono: Tono) : Pieza()
        class Marca(val x: Float, val y: Float, val lado: Float) : Pieza()
        /** Zona tocable: lleva a un [ancla] del documento o abre una [url]. */
        class Enlace(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val ancla: String? = null, val url: String? = null) : Pieza()
    }

    private class Pagina { val piezas = mutableListOf<Pieza>() }

    private val cacheLineas = IdentityHashMap<Bloque, List<Linea>>()

    /**
     * Maqueta y escribe el documento completo en [salida].
     * @return número de páginas.
     */
    fun escribir(salida: OutputStream, bloques: List<Bloque>, titulo: String, asunto: String): Int {
        // 1ª pasada: ubicar anclas (el índice usa números provisionales del mismo ancho).
        val provisional = paginar(bloques) { null }
        val anclas = provisional.anclas
        // 2ª pasada: con los números reales. Las líneas ya están en caché, solo se recoloca.
        val final = paginar(bloques) { a -> anclas[a]?.first }
        check(final.paginas.size == provisional.paginas.size)

        val writer = PdfWriter(salida)
        writer.reservarPaginas(final.paginas.size, formato.ancho, formato.alto)
        val total = final.paginas.size
        final.paginas.forEachIndexed { i, pagina ->
            val vinculos = pagina.piezas.filterIsInstance<Pieza.Enlace>().mapNotNull { e ->
                if (e.url != null) return@mapNotNull PdfWriter.Vinculo(e.x1, e.y1, e.x2, e.y2, url = e.url)
                val destino = final.anclas[e.ancla] ?: return@mapNotNull null
                PdfWriter.Vinculo(e.x1, e.y1, e.x2, e.y2, PdfWriter.Destino(destino.first, destino.second))
            }
            writer.escribirPagina(contenido(writer, pagina, i, total), vinculos)
        }
        writer.cerrar(titulo, asunto, final.marcadores)
        return total
    }

    // ── Paginación ──

    private class Resultado(
        val paginas: List<Pagina>,
        val anclas: Map<String, Pair<Int, Float>>,
        val marcadores: List<PdfWriter.Marcador>
    )

    private fun paginar(bloques: List<Bloque>, numeroDe: (String) -> Int?): Resultado {
        val paginas = mutableListOf(Pagina())
        val anclas = HashMap<String, Pair<Int, Float>>()
        val marcadores = mutableListOf<PdfWriter.Marcador>()
        val hijosPendientes = mutableListOf<PdfWriter.Marcador>()
        var actual: PdfWriter.Marcador? = null

        val arriba = formato.alto - formato.margenSuperior
        val abajo = formato.margenInferior
        var y = arriba                       // borde superior de lo siguiente que se coloca
        val izq = formato.margenLateral

        fun pagina() = paginas.last()
        fun nuevaPagina() { paginas += Pagina(); y = arriba }
        fun alInicio() = y == arriba

        fun cerrarMarcador() {
            actual?.let { marcadores += it.copy(hijos = hijosPendientes.toList()) }
            hijosPendientes.clear()
            actual = null
        }

        fun registrar(ancla: String?, marcador: Marca?) {
            val destino = Pair(paginas.size - 1, y + 6f)
            ancla?.let { anclas[it] = destino }
            marcador?.let { m ->
                val nuevo = PdfWriter.Marcador(m.titulo, PdfWriter.Destino(destino.first, destino.second))
                if (m.nivel == 0) { cerrarMarcador(); actual = nuevo }
                else if (actual != null) hijosPendientes += nuevo
                else marcadores += nuevo
            }
        }

        for ((indice, bloque) in bloques.withIndex()) {
            when (bloque) {
                is Bloque.Parrafo -> {
                    val lineas = lineasDe(bloque)
                    if (lineas.isEmpty()) continue
                    val alto = bloque.interlineado
                    if (!alInicio()) y -= bloque.antes
                    // Títulos: si no cabe el título más dos líneas de lo que sigue, a la siguiente página.
                    if (bloque.conSiguiente && !alInicio()) {
                        val siguiente = bloques.getOrNull(indice + 1)
                        val extra = when (siguiente) {
                            is Bloque.Parrafo -> siguiente.antes + siguiente.interlineado * minOf(2, lineasDe(siguiente).size)
                            is Bloque.Fila -> siguiente.tamano * 1.35f * 2
                            else -> 0f
                        }
                        if (y - lineas.size * alto - bloque.despues - extra < abajo) nuevaPagina()
                    }
                    val relleno = if (bloque.recuadro) RELLENO else 0f
                    if (y - alto - 2 * relleno < abajo) nuevaPagina()
                    registrar(bloque.ancla, bloque.marcador)
                    var i = 0
                    while (i < lineas.size) {
                        var caben = ((y - abajo - 2 * relleno) / alto).toInt()
                        if (caben <= 0 && alInicio()) caben = 1   // línea más alta que la página: se coloca igual
                        val restantes = lineas.size - i
                        if (caben <= 0 || (caben == 1 && restantes > 1 && !alInicio())) {
                            // Evita una línea huérfana al pie: el párrafo empieza en la siguiente página.
                            nuevaPagina(); continue
                        }
                        if (caben < restantes && restantes - caben == 1 && caben > 1) caben -= 1   // sin viudas
                        val n = minOf(caben, restantes)
                        if (bloque.recuadro) {
                            val altoCaja = n * alto + 2 * relleno
                            pagina().piezas += Pieza.Recuadro(izq, y - altoCaja, formato.anchoUtil, altoCaja, 6f, Tono.RELLENO)
                            y -= relleno
                        }
                        repeat(n) { k ->
                            val linea = lineas[i + k]
                            colocarLinea(pagina(), bloque, linea, y, esUltima = i + k == lineas.lastIndex)
                            y -= alto
                        }
                        i += n
                        y -= relleno
                        if (i < lineas.size) nuevaPagina()
                    }
                    y -= bloque.despues
                }

                is Bloque.Cabezal -> {
                    // La primera página no lleva encabezado corrido: la marca ocupa ese lugar.
                    colocarCabezal(pagina(), bloque, y + 24f)
                    y -= 32f
                }

                is Bloque.Tipo -> {
                    if (y - 24f < abajo) nuevaPagina()
                    registrar(bloque.ancla, bloque.marcador)
                    colocarTipo(pagina(), bloque, y)
                    y -= 27f
                }

                is Bloque.Fila -> {
                    val lineas = lineasFila(bloque)
                    val alto = bloque.tamano * 1.4f
                    if (y - lineas.size * alto < abajo) nuevaPagina()
                    pagina().piezas += Pieza.Texto(
                        listOf(Segmento(PdfFont.SANS, WinAnsi.codificar(bloque.etiqueta))), bloque.tamano,
                        izq, y - alto * 0.76f, 0f, Tono.SECUNDARIO
                    )
                    lineas.forEach { l ->
                        pagina().piezas += Pieza.Texto(l.segmentos, l.tamano, izq + bloque.anchoEtiqueta, y - alto * 0.76f, 0f, Tono.TEXTO)
                        y -= alto
                    }
                    y -= bloque.despues
                }

                is Bloque.Regla -> {
                    if (!alInicio()) y -= bloque.antes
                    if (y < abajo) { nuevaPagina(); continue }
                    pagina().piezas += Pieza.Raya(izq, izq + formato.anchoUtil, y)
                    y -= bloque.despues
                }

                is Bloque.Espacio -> if (!alInicio()) { y -= bloque.alto; if (y < abajo) nuevaPagina() }

                Bloque.SaltoDePagina -> if (!alInicio()) nuevaPagina()

                is Bloque.EntradaIndice -> {
                    val alto = bloque.tamano * 2.1f
                    if (y - alto < abajo) nuevaPagina()
                    colocarEntradaIndice(pagina(), bloque, numeroDe(bloque.ancla), y, alto)
                    y -= alto
                }
            }
        }
        cerrarMarcador()
        return Resultado(paginas, anclas, marcadores)
    }

    private fun colocarLinea(pagina: Pagina, b: Bloque.Parrafo, l: Linea, top: Float, esUltima: Boolean) {
        val primera = l === lineasDe(b).first()
        val sangria = b.sangria + if (primera) b.sangriaPrimera else 0f
        val margenCaja = if (b.recuadro) RELLENO else 0f
        val disponible = formato.anchoUtil - sangria - 2 * margenCaja
        var x = formato.margenLateral + sangria + margenCaja
        var tw = 0f
        when (b.alineacion) {
            Alineacion.JUSTIFICADA -> if (!esUltima && !l.forzada && l.espacios > 0) {
                val propuesto = (disponible - l.ancho) / l.espacios
                // Con huecos exagerados (pocas palabras en la línea) se deja a la izquierda.
                if (propuesto in 0f..(l.tamano * 0.9f)) tw = propuesto
            }
            Alineacion.CENTRADA -> x += (disponible - l.ancho) / 2
            Alineacion.DERECHA -> x += disponible - l.ancho
            Alineacion.IZQUIERDA -> {}
        }
        val base = top - (b.interlineado - b.tamano) / 2 - b.tamano * 0.8f
        pagina.piezas += Pieza.Texto(l.segmentos, l.tamano, x, base, tw, b.tono)
        if (b.url != null) {
            val ancho = l.ancho + tw * l.espacios
            pagina.piezas += Pieza.Enlace(x, top - b.interlineado, x + ancho, top, url = b.url)
        }
    }

    private fun colocarCabezal(pagina: Pagina, b: Bloque.Cabezal, top: Float) {
        val izq = formato.margenLateral
        val der = formato.ancho - formato.margenLateral
        fun texto(s: String, f: PdfFont, tamano: Float, x: Float, base: Float, tono: Tono) {
            pagina.piezas += Pieza.Texto(listOf(Segmento(f, WinAnsi.codificar(s))), tamano, x, base, 0f, tono)
        }
        pagina.piezas += Pieza.Marca(izq, top - 29f, 31f)
        texto("SJF Tesis", PdfFont.SERIF_SEMI, 14f, izq + 40f, top - 11.5f, Tono.TEXTO)
        texto("Semanario Judicial de la Federación", PdfFont.SANS, 9f, izq + 40f, top - 25f, Tono.SECUNDARIO)
        texto(b.detalle, PdfFont.SANS, 9f, der - PdfFont.SANS.ancho(b.detalle, 9f), top - 25f, Tono.SECUNDARIO)
        pagina.piezas += Pieza.Raya(izq, der, top - 38f)
    }

    private fun colocarTipo(pagina: Pagina, b: Bloque.Tipo, top: Float) {
        val izq = formato.margenLateral
        val etiqueta = WinAnsi.codificar(b.etiqueta)
        val ancho = PdfFont.SANS_SEMI.ancho(etiqueta, 9f) + 14f
        val base = top - 11.5f
        pagina.piezas += Pieza.Recuadro(izq, top - 16f, ancho, 16f, 3f, if (b.obligatoria) Tono.FONDO_DORADO else Tono.RELLENO)
        pagina.piezas += Pieza.Texto(
            listOf(Segmento(PdfFont.SANS_SEMI, etiqueta)), 9f, izq + 7f, base, 0f,
            if (b.obligatoria) Tono.TEXTO_DORADO else Tono.SECUNDARIO
        )
        if (b.clave.isNotBlank()) {
            pagina.piezas += Pieza.Texto(listOf(Segmento(PdfFont.SANS_SEMI, WinAnsi.codificar(b.clave))), 11f, izq + ancho + 9f, base, 0f, Tono.TEXTO)
        }
    }

    private fun colocarEntradaIndice(pagina: Pagina, e: Bloque.EntradaIndice, numero: Int?, top: Float, alto: Float) {
        val izq = formato.margenLateral + e.nivel * 14f
        val der = formato.ancho - formato.margenLateral
        val base = top - alto * 0.62f
        val numeroTexto = WinAnsi.codificar(numero?.plus(1)?.toString() ?: "000")
        val anchoNumero = PdfFont.SANS_SEMI.ancho(numeroTexto, e.tamano)
        val maxTexto = der - izq - anchoNumero - 20f
        var texto = WinAnsi.codificar(e.texto)
        if (e.fuente.ancho(texto, e.tamano) > maxTexto) {
            // Recorta con «…» para que el número de página siempre quede visible.
            var s = e.texto
            while (s.isNotEmpty() && e.fuente.ancho(WinAnsi.codificar("$s…"), e.tamano) > maxTexto) s = s.dropLast(1)
            texto = WinAnsi.codificar(s.trimEnd() + "…")
        }
        pagina.piezas += Pieza.Texto(listOf(Segmento(e.fuente, texto)), e.tamano, izq, base, 0f, Tono.TEXTO)
        pagina.piezas += Pieza.Texto(listOf(Segmento(PdfFont.SANS_SEMI, numeroTexto)), e.tamano, der - anchoNumero, base, 0f, Tono.ACENTO)
        pagina.piezas += Pieza.Raya(izq, der, top - alto)
        pagina.piezas += Pieza.Enlace(izq, top - alto, der, top, e.ancla)
    }

    // ── Corte de líneas ──

    private class Palabra(val fuente: PdfFont, val bytes: ByteArray, val ancho: Float, val saltoAntes: Boolean, val tono: Tono? = null)

    private fun lineasDe(b: Bloque.Parrafo): List<Linea> = cacheLineas.getOrPut(b) {
        cortar(b.tramos, b.tamano, formato.anchoUtil - b.sangria - (if (b.recuadro) 2 * RELLENO else 0f), b.sangriaPrimera)
    }

    private fun lineasFila(b: Bloque.Fila): List<Linea> = cacheLineas.getOrPut(b) {
        cortar(listOf(Tramo(b.valor, PdfFont.SANS)), b.tamano, formato.anchoUtil - b.anchoEtiqueta, 0f)
    }

    /**
     * Corte voraz de líneas con anchos exactos. Las palabras más anchas que la
     * línea (URLs, cadenas largas) se parten por caracteres.
     */
    private fun cortar(tramos: List<Tramo>, tamano: Float, ancho: Float, sangriaPrimera: Float): List<Linea> {
        val palabras = mutableListOf<Palabra>()
        var saltoPendiente = false
        for (t in tramos) {
            val renglones = t.texto.split('\n')
            renglones.forEachIndexed { r, renglon ->
                if (r > 0) saltoPendiente = true
                for (p in renglon.split(' ')) {
                    if (p.isEmpty()) continue
                    val bytes = WinAnsi.codificar(p)
                    if (bytes.isEmpty()) continue
                    palabras += Palabra(t.fuente, bytes, t.fuente.ancho(bytes, tamano), saltoPendiente, t.tono)
                    saltoPendiente = false
                }
            }
        }
        val lineas = mutableListOf<Linea>()
        var actual = mutableListOf<Palabra>()
        var anchoActual = 0f

        fun disponible() = if (lineas.isEmpty()) ancho - sangriaPrimera else ancho
        fun cerrar(forzada: Boolean) {
            if (actual.isEmpty()) return
            lineas += armar(actual, tamano, forzada)
            actual = mutableListOf(); anchoActual = 0f
        }

        for (p in palabras) {
            if (p.saltoAntes) cerrar(forzada = true)
            val espacio = if (actual.isEmpty()) 0f else actual.last().fuente.anchoEspacio(tamano)
            if (actual.isNotEmpty() && anchoActual + espacio + p.ancho > disponible()) cerrar(forzada = false)
            if (actual.isEmpty() && p.ancho > disponible()) {
                // Palabra más ancha que la línea: se parte en trozos que quepan.
                var resto = p.bytes
                while (resto.isNotEmpty()) {
                    var n = resto.size
                    while (n > 1 && p.fuente.ancho(resto.copyOf(n), tamano) > disponible()) n--
                    val trozo = resto.copyOf(n)
                    actual += Palabra(p.fuente, trozo, p.fuente.ancho(trozo, tamano), false, p.tono)
                    resto = resto.copyOfRange(n, resto.size)
                    if (resto.isNotEmpty()) cerrar(forzada = true)
                    else anchoActual = actual.sumOf { it.ancho.toDouble() }.toFloat()
                }
                continue
            }
            anchoActual += (if (actual.isEmpty()) 0f else espacio) + p.ancho
            actual += p
        }
        cerrar(forzada = true)
        return lineas
    }

    /** Une palabras consecutivas de la misma fuente en un solo segmento (un Tj por fuente). */
    private fun armar(palabras: List<Palabra>, tamano: Float, forzada: Boolean): Linea {
        val segmentos = mutableListOf<Segmento>()
        val buf = ByteArrayOutputStream()
        var fuente = palabras.first().fuente
        var tono = palabras.first().tono
        var ancho = 0f
        var espacios = 0
        palabras.forEachIndexed { i, p ->
            if (i > 0) {
                ancho += palabras[i - 1].fuente.anchoEspacio(tamano)
                espacios++
                if (p.fuente != fuente || p.tono != tono) {
                    buf.write(' '.code)   // el espacio queda con la fuente anterior
                    segmentos += Segmento(fuente, buf.toByteArray(), tono); buf.reset(); fuente = p.fuente; tono = p.tono
                } else buf.write(' '.code)
            }
            buf.write(p.bytes)
            ancho += p.ancho
        }
        segmentos += Segmento(fuente, buf.toByteArray(), tono)
        return Linea(segmentos, tamano, ancho, espacios, forzada)
    }

    // ── Dibujo (operadores PDF) ──

    private fun contenido(writer: PdfWriter, pagina: Pagina, indice: Int, total: Int): ByteArray {
        val out = ByteArrayOutputStream(4096)
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        fun raya(x1: Float, x2: Float, y: Float) = w("0.6 w ${Tono.LINEA.rgb} RG ${n(x1)} ${n(y)} m ${n(x2)} ${n(y)} l S\n")

        // Los rellenos van primero para que el texto quede encima.
        pagina.piezas.filterIsInstance<Pieza.Recuadro>().forEach { w(recuadro(it)) }
        for (p in pagina.piezas) when (p) {
            is Pieza.Texto -> texto(writer, out, p.segmentos, p.tamano, p.x, p.base, p.tw, p.tono)
            is Pieza.Raya -> raya(p.x1, p.x2, p.y)
            is Pieza.Marca -> w(marca(p))
            is Pieza.Recuadro, is Pieza.Enlace -> {}
        }

        // Encabezado corrido (desde la 2.ª página) y pie con número de página.
        val izq = formato.margenLateral
        val der = formato.ancho - formato.margenLateral
        fun fijo(s: String, tamano: Float, y: Float, derecha: Boolean) {
            if (s.isEmpty()) return
            val bytes = WinAnsi.codificar(s)
            val x = if (derecha) der - PdfFont.SANS.ancho(bytes, tamano) else izq
            texto(writer, out, listOf(Segmento(PdfFont.SANS, bytes)), tamano, x, y, 0f, Tono.SECUNDARIO)
        }
        if (indice > 0 && (formato.encabezadoIzq.isNotEmpty() || formato.encabezadoDer.isNotEmpty())) {
            val yEnc = formato.alto - formato.margenSuperior + 28f
            fijo(formato.encabezadoIzq, 8.5f, yEnc, derecha = false)
            fijo(formato.encabezadoDer, 8.5f, yEnc, derecha = true)
            raya(izq, der, yEnc - 8f)
        }
        val yPie = formato.margenInferior - 32f
        raya(izq, der, yPie + 13f)
        fijo(formato.pie, 7.5f, yPie, derecha = false)
        fijo("Página ${indice + 1} de $total", 8.5f, yPie, derecha = true)
        return out.toByteArray()
    }

    /** Rectángulo relleno con esquinas redondeadas. */
    private fun recuadro(r: Pieza.Recuadro): String {
        val (x1, y1) = r.x to r.y
        val (x2, y2) = r.x + r.ancho to r.y + r.alto
        val q = r.radio
        val c = q * (1 - CURVA)
        return "${r.tono.rgb} rg ${n(x1 + q)} ${n(y1)} m ${n(x2 - q)} ${n(y1)} l " +
            "${n(x2 - c)} ${n(y1)} ${n(x2)} ${n(y1 + c)} ${n(x2)} ${n(y1 + q)} c ${n(x2)} ${n(y2 - q)} l " +
            "${n(x2)} ${n(y2 - c)} ${n(x2 - c)} ${n(y2)} ${n(x2 - q)} ${n(y2)} c ${n(x1 + q)} ${n(y2)} l " +
            "${n(x1 + c)} ${n(y2)} ${n(x1)} ${n(y2 - c)} ${n(x1)} ${n(y2 - q)} c ${n(x1)} ${n(y1 + q)} l " +
            "${n(x1)} ${n(y1 + c)} ${n(x1 + c)} ${n(y1)} ${n(x1 + q)} ${n(y1)} c f\n"
    }

    /**
     * La marca de la app (balanza con un libro abierto por brazo). Usa las
     * coordenadas de res/drawable/ic_launcher_foreground.xml: el dibujo mide
     * 59 unidades desde (24.5, 24) y su eje vertical apunta hacia abajo.
     */
    private fun marca(m: Pieza.Marca): String {
        val e = m.lado / 59f
        fun escala(v: Float) = String.format(java.util.Locale.US, "%.4f", v)
        fun platillo(x: Float): String {
            val (rx, ry) = 10f * CURVA to 9.4f * CURVA
            return "${n(x)} 41.5 m ${n(x - 7.6f)} 56 l ${n(x)} 41.5 m ${n(x + 7.6f)} 56 l S " +
                "${n(x - 10)} 55 m ${n(x + 10)} 55 l ${n(x + 10)} ${n(55 + ry)} ${n(x + rx)} 64.4 ${n(x)} 64.4 c " +
                "${n(x - rx)} 64.4 ${n(x - 10)} ${n(55 + ry)} ${n(x - 10)} 55 c f "
        }
        return "q ${escala(e)} 0 0 ${escala(-e)} ${n(m.x - 24.5f * e)} ${n(m.y + 78f * e)} cm " +
            "${Tono.DORADO.rgb} rg ${Tono.DORADO.rgb} RG 2.2 w 1 j " +
            "51.6 46.8 4.8 25.2 re f " +
            "44 71 m 64 71 l 65.66 71 67 72.34 67 74 c 67 77.6 l 41 77.6 l 41 74 l 41 72.34 42.34 71 44 71 c f " +
            "53 45.6 m 47.6 41 39 39.2 28 39.2 c 28 42.2 l 39 42.2 47.6 44.2 53 48.8 c f " +
            "55 45.6 m 60.4 41 69 39.2 80 39.2 c 80 42.2 l 69 42.2 60.4 44.2 55 48.8 c f " +
            platillo(34.5f) + platillo(73.5f) +
            "${Tono.ACENTO.rgb} rg 53 36.5 m 48.4 31.9 40 29.5 28 29.5 c 28 37.1 l 39 37.1 47.6 39.1 53 43.9 c f " +
            "55 36.5 m 59.6 31.9 68 29.5 80 29.5 c 80 37.1 l 69 37.1 60.4 39.1 55 43.9 c f Q\n"
    }

    private fun texto(
        writer: PdfWriter, out: ByteArrayOutputStream, segmentos: List<Segmento>,
        tamano: Float, x: Float, base: Float, tw: Float, tono: Tono
    ) {
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        w("BT ${n(tw)} Tw 1 0 0 1 ${n(x)} ${n(base)} Tm")
        var color: Tono? = null
        for (s in segmentos) {
            writer.usar(s.fuente, s.bytes)
            val propio = s.tono ?: tono
            if (propio != color) { w(" ${propio.rgb} rg"); color = propio }
            w(" /${s.fuente.recurso} ${n(tamano)} Tf ")
            val ttf = s.fuente.ttf
            w("[(")
            s.bytes.forEachIndexed { i, b ->
                val ajuste = if (i > 0) ttf.interletraje(s.bytes[i - 1], b) else 0
                if (ajuste != 0) w(")${-ajuste}(")
                when (b.toInt() and 0xFF) {
                    '('.code, ')'.code, '\\'.code -> { out.write('\\'.code); out.write(b.toInt()) }
                    else -> out.write(b.toInt())
                }
            }
            w(")] TJ")
        }
        w(" ET\n")
    }

    private fun n(v: Float) = PdfWriter.num(v)

    private companion object {
        /** Aire entre el borde de un recuadro y su texto. */
        const val RELLENO = 11f

        /** Punto de control que aproxima un cuarto de círculo con una curva de Bézier. */
        const val CURVA = 0.5523f
    }
}
