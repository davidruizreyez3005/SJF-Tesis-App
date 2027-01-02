package mx.sjf.tesis.data.remote.sise

import kotlinx.coroutines.runBlocking
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.DocumentoSise
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.OrdenSentencias
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.fechaSiseLarga
import mx.sjf.tesis.data.model.sentenciasAJson
import mx.sjf.tesis.data.model.sentenciasDeJson
import mx.sjf.tesis.data.util.CitaSentencia
import mx.sjf.tesis.data.util.EstiloCitaSentencia
import mx.sjf.tesis.data.util.TipoArchivo
import mx.sjf.tesis.data.util.describirArchivo
import mx.sjf.tesis.viewmodel.SentenciasViewModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SiseJsonTest {

    private fun filtros(c: ConsultaSentencias) = SiseJson.busqueda(c, 1).getJSONObject("FiltrosPrimarios")

    @Test
    fun unTemaSeBuscaEnElTemaYEnElContenido() {
        val f = filtros(ConsultaSentencias("pensión alimenticia"))
        listOf("Tema", "Contenido").forEach {
            val o = f.getJSONObject(it)
            assertEquals("pensión alimenticia", o.getString("ValorCondicion"))
            assertEquals(1, o.getInt("CondicionOperador"))
            assertEquals(1, o.getInt("IdTipoCampo"))
            assertFalse(o.has("RangoPalabras"))
        }
        assertEquals("lo que no se eligió no se envía", setOf("Tema", "Contenido"), f.keySet())
    }

    @Test
    fun lasPalabrasCercanasLlevanDistancia() {
        val o = filtros(ConsultaSentencias("daño moral", ModoTexto.CERCANAS, distancia = 25)).getJSONObject("Contenido")
        assertEquals(4, o.getInt("CondicionOperador"))
        assertEquals(25, o.getInt("RangoPalabras"))
    }

    @Test
    fun unNumeroDeExpedienteNoSeBuscaComoTexto() {
        val f = filtros(ConsultaSentencias(" 123 / 2024 "))
        assertEquals("123/2024", f.getString("AsuntoExpediente"))
        assertEquals(setOf("AsuntoExpediente"), f.keySet())
        assertNull(ConsultaSentencias("123/24").expediente)
    }

    @Test
    fun filtrosFechasYOrden() {
        val c = ConsultaSentencias(
            filtros = mapOf(CampoSise.MATERIA to setOf("Civil", "Penal"), CampoSise.CIUDAD to emptySet()),
            desde = LocalDate.of(2023, 1, 5), hasta = LocalDate.of(2024, 12, 31), orden = OrdenSentencias.ORGANO
        )
        val o = SiseJson.busqueda(c, 3)
        val f = o.getJSONObject("FiltrosPrimarios")
        assertEquals("""["Civil","Penal"]""", f.getJSONArray("Materia").toString())
        assertEquals("05-01-2023", f.getString("FechaInicio"))
        assertEquals("31-12-2024", f.getString("FechaFinal"))
        assertFalse(f.has("Ciudad"))
        val p = o.getJSONObject("Paginate")
        assertEquals(3, p.getInt("page"))
        assertEquals("OrganoNombreOficial", p.getJSONObject("order").getString("field"))
    }

    @Test
    fun elCatalogoUsaMenosUnoParaCualquiera() {
        val o = SiseJson.catalogos(ConsultaSentencias(filtros = mapOf(CampoSise.ESTADO to setOf("Jalisco"))))
        assertEquals(-1, o.getInt("Materia"))
        assertEquals("""["Jalisco"]""", o.getJSONArray("Estado").toString())
    }

    @Test
    fun leeUnaPaginaConFragmentos() = runBlocking {
        val p = SiseApi(TransporteDePrueba()).buscar(ConsultaSentencias("pensión alimenticia"))
        assertEquals(60, p.total)
        assertEquals(3, p.paginas)
        val s = p.sentencias.first()
        assertEquals("100/2024", s.expediente)
        assertEquals(40000001L, s.neun)
        assertEquals("Persona Juzgadora de Prueba", s.titular)
        assertTrue(s.fragmentos.single().contains("<em>pensión</em>"))
        assertTrue(s.conDocumento)
        assertFalse(p.sentencias[2].conDocumento)
    }

    @Test
    fun toleraNulosYCamposFaltantes() {
        val p = SiseJson.pagina(JSONObject("""{"datosTabla":[{"AsuntoNeunId":5,"Tema":null},{"Tema":"sin número"}]}"""))
        assertEquals(1, p.sentencias.size)
        assertEquals("", p.sentencias[0].tema)
        assertEquals("NEUN 5", p.sentencias[0].titulo)
        assertEquals(0, SiseJson.pagina(null).sentencias.size)
    }

    @Test
    fun elCuatrocientosCuatroEsListaVacia() = runBlocking {
        val t = TransporteDePrueba()
        t.fallas += mapOf("lista-resoluciones" to 404, "registro-info" to 451, "buscar" to 500)
        val api = SiseApi(t)
        assertTrue(api.resoluciones(1).isEmpty())
        assertTrue(api.registro(1).isEmpty())
        assertThrows(SiseException::class.java) { runBlocking { api.buscar(ConsultaSentencias("x")) } }
        Unit
    }

    @Test
    fun juntaTodasLasPaginasDeResoluciones() = runBlocking {
        val t = TransporteDePrueba()
        t.listas = listOf((1..10).map { t.resolucion(it, 1) }, (11..13).map { t.resolucion(it, 1) })
        assertEquals((1L..13L).toList(), SiseApi(t).resoluciones(1).map { it.sintesisOrden })
        assertEquals(2, t.pedidos.size)
    }

    @Test
    fun elRegistroQuitaLosRenglonesVacios() = runBlocking {
        val sec = SiseApi(TransporteDePrueba()).registro(1).single()
        assertEquals(listOf("Fecha de ingreso" to "05/01/2024", "Sentido de la resolución" to "Ampara"), sec.datos)
    }

    @Test
    fun unaRespuestaSinExitoMuestraSuMensaje() {
        val e = assertThrows(SiseException::class.java) { SiseJson.datos("""{"success":false,"message":"Sin permiso"}""") }
        assertEquals("Sin permiso", e.message)
        assertThrows(SiseException::class.java) { SiseJson.datos("<html>") }
    }

    @Test
    fun versionPublica() {
        val url = "https://sise.cjf.gob.mx/SVP/word1.aspx?arch=prueba.pdf"
        val enlace = SiseJson.documento("""{"success":true,"data":{"idResultado":2,"fileBase64":null,"sURLVesionPublica":"$url"}}""")
        assertEquals(url, (enlace as DocumentoSise.Enlace).url)
        val archivo = SiseJson.documento("""{"success":true,"data":{"idResultado":1,"fileBase64":"JVBERi0xLjQ="}}""") as DocumentoSise.Archivo
        assertEquals(FormatoSentencia.PDF, FormatoSentencia.de(archivo.bytes))
        val e = assertThrows(SiseException::class.java) { SiseJson.documento("""{"success":false,"message":"Asunto reservado","data":null}""") }
        assertEquals("Asunto reservado", e.message)
        assertNull(FormatoSentencia.de("<html><body>".toByteArray()))
    }

    @Test
    fun soloSeDescargaDeServidoresOficialesYConHttps() {
        assertEquals("https://sise.cjf.gob.mx/SVP/a.aspx?arch=1", direccionOficial("http://sise.cjf.gob.mx/SVP/a.aspx?arch=1").toString())
        assertEquals("sise.cjf.gob.mx", direccionOficial("https://sise.cjf.gob.mx/x")!!.host)
        listOf("https://ejemplo.com/a.pdf", "https://sise.cjf.gob.mx.ejemplo.com/a", "https://otracjf.gob.mx/a", "file:///a", "javascript:1", "")
            .forEach { assertNull(it, direccionOficial(it)) }
    }

    private val s = Sentencia(
        40000001, 3, 1, "123/2024", "Amparo Directo", "Primer Tribunal Colegiado de prueba", "Persona", materia = "Civil",
        fecha = "12-03-2024", tema = "Pensión  alimenticia", sintesis = "Síntesis", fragmentos = listOf("<em>x</em>")
    )

    @Test
    fun citas() {
        assertEquals(
            "Sirve de apoyo, como criterio orientador, la sentencia dictada en el expediente de amparo directo 123/2024, del índice del " +
                "Primer Tribunal Colegiado de prueba, de fecha 12 de marzo de 2024, cuya versión pública puede consultarse en el Buscador de " +
                "Sentencias del Poder Judicial de la Federación (SISE), con el Número de Expediente Único Nacional (NEUN) 40000001.\n\nTema: Pensión alimenticia",
            CitaSentencia.construir(s, EstiloCitaSentencia.ESCRITO)
        )
        assertEquals("Amparo Directo 123/2024, Primer Tribunal Colegiado de prueba, 12 de marzo de 2024, NEUN 40000001.", CitaSentencia.construir(s, EstiloCitaSentencia.BREVE))
        assertTrue(CitaSentencia.construir(s, EstiloCitaSentencia.FICHA).endsWith("Consulta: https://ejusticia.cjf.gob.mx/BuscadorSISE/#/Detalle/40000001"))
    }

    @Test
    fun guardarYLeer() {
        assertEquals(listOf(s.copy(fragmentos = emptyList())), sentenciasDeJson(listOf(s).sentenciasAJson()))
        assertTrue(sentenciasDeJson("basura").isEmpty())
    }

    @Test
    fun nombresYFechas() {
        val nombre = SentenciasViewModel.nombreDeArchivo(s, "pdf")
        assertEquals("Sentencia_123-2024_40000001_3-1.pdf", nombre)
        val d = describirArchivo(nombre)
        assertEquals(TipoArchivo.SENTENCIA, d.tipo)
        assertEquals("123/2024 · NEUN 40000001", d.titulo)
        assertEquals("1 de enero de 2025", fechaSiseLarga("01/01/2025"))
        assertEquals("sin fecha", fechaSiseLarga("sin fecha"))
    }
}
