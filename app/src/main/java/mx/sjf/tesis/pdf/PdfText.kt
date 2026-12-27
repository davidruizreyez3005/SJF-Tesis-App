package mx.sjf.tesis.pdf

import java.text.Normalizer

/**
 * Fuentes de los documentos, las mismas familias que la app: serif (Source
 * Serif 4) para lo que dice el documento jurídico, y sans (Source Sans 3) para
 * datos, títulos de sección, encabezado y pie. Se incrustan reducidas a las
 * letras que usa cada documento (ver [FuenteTtf]).
 */
enum class PdfFont(val recurso: String, val nombrePs: String, archivo: String, val serif: Boolean, val seminegra: Boolean) {
    SERIF("F1", "SJFSerif-Regular", "serif.ttf", serif = true, seminegra = false),
    SERIF_SEMI("F2", "SJFSerif-Semibold", "serif-seminegra.ttf", serif = true, seminegra = true),
    SANS("F3", "SJFSans-Regular", "sans.ttf", serif = false, seminegra = false),
    SANS_SEMI("F4", "SJFSans-Semibold", "sans-seminegra.ttf", serif = false, seminegra = true);

    val ttf: FuenteTtf by lazy {
        val ruta = "/fuentes-pdf/$archivo"
        val flujo = checkNotNull(PdfFont::class.java.getResourceAsStream(ruta)) { "Falta la fuente $ruta" }
        FuenteTtf(flujo.use { it.readBytes() })
    }

    /** Ancho en puntos de un texto ya codificado en WinAnsi, con su interletraje. */
    fun ancho(codificado: ByteArray, tamano: Float): Float {
        val f = ttf
        var milesimas = 0
        for (i in codificado.indices) {
            milesimas += f.anchos[codificado[i].toInt() and 0xFF]
            if (f.tieneInterletraje && i > 0) milesimas += f.interletraje(codificado[i - 1], codificado[i])
        }
        return milesimas * tamano / 1000f
    }

    fun ancho(texto: String, tamano: Float): Float = ancho(WinAnsi.codificar(texto), tamano)

    fun anchoEspacio(tamano: Float): Float = ttf.anchos[32] * tamano / 1000f
}

/** Color de impresión. Los valores son los del tema claro de la app (ui/theme/Color.kt). */
enum class Tono(rgb: Int) {
    TEXTO(0x16202C), SECUNDARIO(0x55626F), ACENTO(0x1D3C66), DORADO(0x80590E),
    TEXTO_DORADO(0x5A3F08), FONDO_DORADO(0xF7EBD0), RELLENO(0xF0F3F7), LINEA(0xD3DAE3);

    /** Los tres componentes, como los espera un operador «rg» o «RG». */
    val rgb: String = listOf(16, 8, 0).joinToString(" ") { PdfWriter.num(((rgb shr it) and 0xFF) / 255f) }
}

/**
 * Codificación WinAnsi (un byte por carácter). Cubre todo el
 * español: vocales acentuadas, ñ, ü, ¿, ¡, «», comillas tipográficas, rayas.
 * Lo que no existe en WinAnsi se sustituye por su equivalente más cercano.
 */
object WinAnsi {

    // Bloque 0x80–0x9F de WinAnsi (los demás códigos coinciden con Latin-1).
    private val ESPECIALES = mapOf(
        '€' to 0x80, '‚' to 0x82, 'ƒ' to 0x83, '„' to 0x84, '…' to 0x85, '†' to 0x86, '‡' to 0x87,
        'ˆ' to 0x88, '‰' to 0x89, 'Š' to 0x8A, '‹' to 0x8B, 'Œ' to 0x8C, 'Ž' to 0x8E,
        '‘' to 0x91, '’' to 0x92, '“' to 0x93, '”' to 0x94, '•' to 0x95, '–' to 0x96, '—' to 0x97,
        '˜' to 0x98, '™' to 0x99, 'š' to 0x9A, '›' to 0x9B, 'œ' to 0x9C, 'ž' to 0x9E, 'Ÿ' to 0x9F
    )

    private val DE_CODIGO = ESPECIALES.entries.associate { (c, codigo) -> codigo to c }

    // Sustituciones para caracteres frecuentes en los textos de la SCJN que no
    // están en WinAnsi.
    private val SUSTITUTOS = mapOf(
        '№' to "No.", '−' to "-", '‐' to "-", '‑' to "-", '‒' to "–", '―' to "—",
        '\u00A0' to " ", '\u2002' to " ", '\u2003' to " ", '\u2007' to " ", '\u2009' to " ", '\u202F' to " ",
        '\u200B' to "", '\u200C' to "", '\u200D' to "", '\uFEFF' to "", '\u00AD' to "",
        '′' to "'", '″' to "\"", '→' to "->", '←' to "<-", '≤' to "<=", '≥' to ">=", '≠' to "!=",
        'ﬁ' to "fi", 'ﬂ' to "fl", '\t' to " ", '✓' to "", '▪' to "•", '◦' to "•", '●' to "•"
    )

    /** Código WinAnsi de un carácter, o null si no existe. */
    fun codigo(c: Char): Int? = when {
        c in ' '..'~' -> c.code
        c.code in 0xA0..0xFF -> c.code
        else -> ESPECIALES[c]
    }

    /** Carácter de un código WinAnsi, o null si el código no se usa. */
    fun unicode(codigo: Int): Char? = when (codigo) {
        in 0x20..0x7E, in 0xA0..0xFF -> codigo.toChar()
        else -> DE_CODIGO[codigo]
    }

    /**
     * Convierte texto Unicode a bytes WinAnsi. Lo que no tiene equivalente
     * directo se sustituye ([SUSTITUTOS]) o se le quitan los diacríticos
     * («ā» → «a»); en último caso queda «?».
     */
    fun codificar(texto: String): ByteArray {
        val salida = java.io.ByteArrayOutputStream(texto.length)
        for (c in texto) {
            // Primero las sustituciones: p. ej. el guion suave (U+00AD) está en
            // Latin-1 pero no debe imprimirse a mitad de palabra.
            val sustituto = SUSTITUTOS[c]
            if (sustituto != null) {
                for (s in sustituto) salida.write(codigo(s) ?: '?'.code)
                continue
            }
            val directo = codigo(c)
            if (directo != null) { salida.write(directo); continue }
            if (c == '\n' || c == '\r') { salida.write(' '.code); continue }
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
                .firstOrNull { codigo(it) != null }
            salida.write(base?.let { codigo(it) } ?: '?'.code)
        }
        return salida.toByteArray()
    }
}
