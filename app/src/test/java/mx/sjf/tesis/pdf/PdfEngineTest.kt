package mx.sjf.tesis.pdf

import mx.sjf.tesis.data.model.Ejecutoria
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.model.Voto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Motor PDF propio: codificación, métricas, validez del archivo y paginación. */
class PdfEngineTest {

    // ── Codificación y métricas ──

    @Test
    fun winAnsi_cubreElEspanol() {
        val texto = "áéíóú ÁÉÍÓÚ ñÑ üÜ ¿¡ «» “” ‘’ – — … § °"
        val bytes = WinAnsi.codificar(texto)
        assertEquals(texto.length, bytes.size)            // un byte por carácter, sin sustituciones
        assertFalse(bytes.any { it == '?'.code.toByte() })
        assertEquals(0xE1, bytes[0].toInt() and 0xFF)       // á
        assertEquals(0x97, WinAnsi.codificar("—")[0].toInt() and 0xFF)
    }

    @Test
    fun winAnsi_sustitutosYGuionSuave() {
        assertArrayEquals("No. 5".toByteArray(Charsets.ISO_8859_1), WinAnsi.codificar("№ 5"))
        assertArrayEquals("Constitucion".toByteArray(), WinAnsi.codificar("Consti­tucion"))   // guion suave fuera
        assertArrayEquals("a-b".toByteArray(), WinAnsi.codificar("a−b"))
        assertArrayEquals("a".toByteArray(), WinAnsi.codificar("ā"))                               // sin diacrítico
    }

    @Test
    fun fuentes_cubrenWinAnsi() {
        for (f in PdfFont.entries) for (codigo in 33..255) {
            val c = WinAnsi.unicode(codigo) ?: continue
            assertTrue("${f.nombrePs}: «$c»", f.ttf.anchos[codigo] > 0 || c == '\u00AD')
        }
        assertEquals(PdfFont.SERIF.ancho("a", 10f), PdfFont.SERIF.ancho("á", 10f), 0.001f)
    }

    @Test
    fun interletraje_acercaLosParesDelRubro() {
        val f = PdfFont.SERIF_SEMI
        assertTrue(f.ancho("AV", 10f) < f.ancho("A", 10f) + f.ancho("V", 10f))
        assertEquals(PdfFont.SERIF.ancho("A", 10f) + PdfFont.SERIF.ancho("V", 10f), PdfFont.SERIF.ancho("AV", 10f), 0.001f)
    }

    @Test
    fun fuenteReducida_soloLasLetrasUsadas() {
        val completa = PdfFont.SERIF.ttf
        val usados = BooleanArray(256).also { u -> for (b in WinAnsi.codificar("ñandú")) u[b.toInt() and 0xFF] = true }
        val reducida = completa.subconjunto(usados)
        assertTrue("${reducida.size} bytes", reducida.size < 7_000)
        // Sigue siendo una fuente legible, con los mismos anchos.
        assertArrayEquals(completa.anchos, FuenteTtf(reducida).anchos)
        // La suma de control de un archivo TrueType completo es siempre esta.
        var suma = 0
        for (i in reducida.indices) suma += (reducida[i].toInt() and 0xFF) shl (24 - 8 * (i % 4))
        assertEquals(0xB1B0AFBA.toInt(), suma)
    }

    // ── Validez del archivo ──

    /** Comprueba encabezado, %%EOF y que cada entrada de la tabla xref apunte a su objeto. */
    private fun validar(pdf: ByteArray): Int {
        val s = String(pdf, Charsets.ISO_8859_1)
        assertTrue(s.startsWith("%PDF-1.4"))
        assertTrue(s.trimEnd().endsWith("%%EOF"))
        val inicioXref = Regex("startxref\\n(\\d+)").find(s)!!.groupValues[1].toInt()
        assertTrue(s.startsWith("xref", inicioXref))
        val cabecera = Regex("xref\\n0 (\\d+)\\n").find(s, inicioXref)!!
        val total = cabecera.groupValues[1].toInt()
        var pos = cabecera.range.last + 1 + 20                  // se salta la entrada 0
        for (n in 1 until total) {
            val offset = s.substring(pos, pos + 10).toInt()
            assertTrue("objeto $n en $offset", s.startsWith("$n 0 obj", offset))
            pos += 20
        }
        return Regex("/Type /Page /Parent").findAll(s).count()
    }

    /** Vínculos dentro del documento (los marcadores también usan /Dest, pero no son anotaciones). */
    private fun vinculosInternos(s: String) = Regex("""/Subtype /Link /Border \[0 0 0\] /Rect \[[^\]]*\] /Dest""").findAll(s).count()

    private fun escribir(doc: DocumentoPdf): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        val paginas = doc.escribir(out)
        return out.toByteArray() to paginas
    }

    // ── Documentos ──

    private val parrafoLargo = "Esta es una oración de prueba con acentos, eñes y palabras largas como constitucionalidad. "

    private val tesis = Tesis(
        registro = 175940, clave = "P./J. 2/2006", tipo = "Jurisprudencia", epoca = "Novena Época", instancia = "Pleno",
        materia = "Constitucional, Penal", fuente = "Semanario Judicial de la Federación y su Gaceta",
        volumen = "Tomo XXIII, Febrero de 2006", pagina = "5",
        rubro = "EXTRADICIÓN. LA PRISIÓN VITALICIA NO CONSTITUYE UNA PENA INUSITADA.",
        texto = "<p>Hechos: ${parrafoLargo.repeat(4)}</p><p>${parrafoLargo.repeat(6)}</p><p>PLENO.</p>",
        precedente = "Solicitud de modificación de jurisprudencia 2/2005-PL. 29 de noviembre de 2005. Mayoría de seis votos.",
        ejecutorias = listOf(19501), votos = listOf(20582)
    )

    private val ejecutoria = Ejecutoria(
        19501, "Solicitud de sustitución de jurisprudencia 2/2005-PL", "RUBRO UNO.\nRUBRO DOS.",
        "Novena Época", "Pleno", "Semanario Judicial de la Federación y su Gaceta", "Tomo XXIII, Mayo de 2006", "", "339", "",
        (1..400).joinToString("") { i -> if (i % 50 == 0) "<p>CONSIDERANDO $i:</p>" else "<p>${parrafoLargo.repeat(3)}</p>" }
    )

    private val voto = Voto(20582, "Voto paralelo del Ministro Sergio Salvador Aguirre Anguiano", "paralelo",
        "<p>Voto paralelo del Ministro Sergio Salvador Aguirre Anguiano.</p><p>${parrafoLargo.repeat(10)}</p>", "")

    @Test
    fun tesis_pdfValidoYCompacto() {
        val (pdf, paginas) = escribir(DocumentosPdf.tesis(tesis, listOf(ejecutoria), listOf(voto)))
        assertEquals(paginas, validar(pdf))
        assertTrue("una tesis cabe en pocas páginas: $paginas", paginas in 1..3)
        assertTrue("las fuentes van reducidas a lo que se usa: ${pdf.size}", pdf.size < 60_000)
        assertEquals("Tesis_P-J-2-2006_175940.pdf", DocumentosPdf.tesis(tesis).nombreArchivo)
    }

    @Test
    fun ejecutoriaLarga_paginaYSeMantieneLigera() {
        val (pdf, paginas) = escribir(DocumentosPdf.ejecutoria(ejecutoria, tesis))
        assertEquals(paginas, validar(pdf))
        assertTrue("400 párrafos ocupan muchas páginas: $paginas", paginas > 30)
        // Las fuentes se incrustan una sola vez: el costo por página es solo el del texto.
        assertTrue("${pdf.size / paginas} bytes por página", pdf.size / paginas < 4_000)
        // Los encabezados en mayúsculas forman el índice lateral (marcadores).
        assertTrue(String(pdf, Charsets.ISO_8859_1).contains("/Type /Outlines"))
    }

    @Test
    fun expediente_indiceConVinculosYMarcadores() {
        val (pdf, paginas) = escribir(DocumentosPdf.expediente(tesis, listOf(ejecutoria), listOf(voto)))
        assertEquals(paginas, validar(pdf))
        val s = String(pdf, Charsets.ISO_8859_1)
        assertEquals("5 renglones del índice con vínculo (tesis, 2 títulos de sección, ejecutoria, voto)", 5, vinculosInternos(s))
        assertTrue(s.contains("/PageMode /UseOutlines"))
    }

    @Test
    fun compilacion_unaSeccionPorTesis() {
        val varias = (1..5).map { tesis.copy(registro = 175940L + it) }
        val (pdf, paginas) = escribir(DocumentosPdf.compilacion(varias, "x.pdf"))
        assertEquals(paginas, validar(pdf))
        assertTrue(paginas >= 6)   // índice + al menos una página por tesis
        assertEquals(5, vinculosInternos(String(pdf, Charsets.ISO_8859_1)))
    }

    @Test
    fun encabezadosDeSentencia() {
        assertTrue(DocumentosPdf.esEncabezado("CONSIDERANDO:"))
        assertTrue(DocumentosPdf.esEncabezado("R E S U L T A N D O"))
        assertTrue(DocumentosPdf.esEncabezado("PLENO."))
        assertFalse(DocumentosPdf.esEncabezado("México, Distrito Federal."))
        assertFalse(DocumentosPdf.esEncabezado("A".repeat(120)))
    }

    @Test
    fun parrafosLargosSinPalabrasCortadas() {
        // Una «palabra» más ancha que la línea (p. ej. una URL) no rompe la maquetación.
        val url = "https://sjf2.scjn.gob.mx/" + "x".repeat(400)
        val (pdf, paginas) = escribir(DocumentosPdf.voto(voto.copy(texto = "<p>Título.</p><p>$url</p>")))
        assertEquals(paginas, validar(pdf))
    }

    /** Texto de cada página, sin comprimir y sin los ajustes de interletraje. */
    private fun textoDe(pdf: ByteArray): String {
        val s = String(pdf, Charsets.ISO_8859_1)
        return Regex("""<< /Length (\d+) /Filter /FlateDecode >>\nstream\n""").findAll(s).joinToString("\n") { m ->
            val inicio = m.range.last + 1
            val flujo = java.util.zip.InflaterInputStream(pdf.inputStream(inicio, m.groupValues[1].toInt()))
            String(flujo.readBytes(), Charsets.ISO_8859_1).replace(Regex("""\)-?\d+\("""), "")
        }
    }

    @Test
    fun voto_primerParrafoLargoNoSeVuelveTitulo() {
        val corto = textoDe(escribir(DocumentosPdf.voto(voto)).first)
        assertEquals(1, Regex("Voto paralelo del Ministro").findAll(corto).count())
        val largo = textoDe(escribir(DocumentosPdf.voto(voto.copy(texto = "<p>Disiento. ${parrafoLargo.repeat(6)}</p>"))).first)
        assertTrue("el título sale del registro", largo.contains("Voto paralelo del Ministro"))
        assertTrue("el párrafo va como texto", Regex("""/F1 10 Tf \[\(Disiento""").containsMatchIn(largo))
    }

    @Test
    fun tipo_doradoSoloEnJurisprudencia() {
        val dorado = "${Tono.FONDO_DORADO.rgb} rg"
        assertTrue(textoDe(escribir(DocumentosPdf.tesis(tesis)).first).contains(dorado))
        val aislada = textoDe(escribir(DocumentosPdf.tesis(tesis.copy(tipo = "Tesis Aislada"))).first)
        assertFalse(aislada.contains(dorado))
        assertTrue(aislada.contains("Tesis aislada"))
    }

    @Test
    fun tesis_enlacesAlSitioOficialYMarcadores() {
        val (pdf, _) = escribir(DocumentosPdf.tesis(tesis, listOf(ejecutoria), listOf(voto)))
        val s = String(pdf, Charsets.ISO_8859_1)
        // La dirección de la tesis, el precedente y el voto abren su página en sjf2.
        for (url in listOf(tesis.urlDetalle, ejecutoria.urlDetalle, voto.urlDetalle)) {
            assertTrue(url, s.contains("/S /URI /URI ($url)"))
        }
        // El índice lateral incluye el rubro y la forma de citar.
        for (m in listOf("Rubro y texto", "Precedente de la tesis", "Votos", "Forma de citar")) {
            assertTrue(m, s.contains("/Title ${PdfWriter.textoPdf(m)}"))
        }
    }

    @Test
    fun fuentesIncrustadas_unaVezYSoloLasUsadas() {
        val s = String(escribir(DocumentosPdf.ejecutoria(ejecutoria, tesis)).first, Charsets.ISO_8859_1)
        assertEquals(4, Regex("/FontFile2 ").findAll(s).count())
        assertFalse("todas van incrustadas", s.contains("/Subtype /Type1"))
    }

    @Test
    fun cadenaAscii_escapaYCodifica() {
        assertEquals("(https://x.mx/a\\(1\\))", PdfWriter.cadenaAscii("https://x.mx/a(1)"))
        assertEquals("(https://x.mx/%C3%B1)", PdfWriter.cadenaAscii("https://x.mx/ñ"))
    }
}
