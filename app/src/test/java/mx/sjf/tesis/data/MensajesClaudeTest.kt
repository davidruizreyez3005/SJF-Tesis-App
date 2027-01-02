package mx.sjf.tesis.data

import mx.sjf.tesis.data.model.AsuntoClaude
import mx.sjf.tesis.data.model.BusquedaSugerida
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.HallazgosClaude
import mx.sjf.tesis.data.model.MateriaSugerida
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.model.asuntoAJson
import mx.sjf.tesis.data.model.asuntoDeJson
import mx.sjf.tesis.data.util.MensajesClaude
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MensajesClaudeTest {

    private val asunto = AsuntoClaude("The father stopped paying support", "Que pague", "Jalisco", "")

    @Test
    fun leeElFormatoPedido() {
        val b = MensajesClaude.busquedas(
            """
            Claro. El problema principal es la pensión | no es una búsqueda.

            ```
            TESIS | presunción necesidad alimentaria | CERCANAS | Civil | Probar que la necesita
            SENTENCIAS | pensión alimenticia provisional | EXACTA | Civil | Casos parecidos
            SENTENCIAS | despido injustificado | EXACTA | Laboral | Otro tema
            TESIS | interés superior | EXACTA | Todas | General
            ```
            ¿Quieres que siga?
            """.trimIndent()
        )
        assertEquals(4, b.size)
        assertEquals(BusquedaSugerida(false, "presunción necesidad alimentaria", ModoTexto.CERCANAS, MateriaSugerida.CIVIL, "Probar que la necesita"), b[0])
        assertEquals(setOf("Trabajo"), b[2].consulta().filtros[CampoSise.MATERIA])
        assertNull(b[3].materia)
        assertEquals("General", b[3].motivo)
    }

    @Test
    fun toleraVinetasTablasNegritasYComillas() {
        val b = MensajesClaude.busquedas(
            """
            | FUENTE | FRASE | MODO | MATERIA | PARA QUÉ SIRVE |
            |---|---|---|---|---|
            | Tesis | «daño moral» | Exacta | Civil (familiar) | Uno |
            1. **SENTENCIAS** | "capacidad económica" | cercanas | Mercantil | Dos
            - `Sentencias | embargo | CERCANAS`
            • Jurisprudencia | suplencia de la queja
            TESIS | Daño  moral | exacta | civil | repetida
            """.trimIndent()
        )
        assertEquals(listOf("daño moral", "capacidad económica", "embargo", "suplencia de la queja"), b.map { it.frase })
        assertEquals(listOf(false, true, true, false), b.map { it.enSentencias })
        assertEquals(MateriaSugerida.CIVIL, b[0].materia)
        assertNull("el Semanario no filtra por mercantil", b[1].copy(enSentencias = false).materiaAplicada)
        assertEquals("una sola palabra no tiene cercanas", ModoTexto.FRASE, b[2].modo)
    }

    @Test
    fun noConfundeLoQueLaAppEnvio() {
        val pregunta = MensajesClaude.pregunta(asunto)
        assertTrue(MensajesClaude.esPropio(pregunta))
        assertTrue(MensajesClaude.busquedas(pregunta).isEmpty())
        // Aunque Claude repita las instrucciones, el ejemplo del formato no es una búsqueda.
        assertTrue(MensajesClaude.busquedas("Entendido:\n" + pregunta).isEmpty())
        assertTrue(MensajesClaude.busquedas("pensión alimenticia").isEmpty())
    }

    @Test
    fun laPreguntaSoloLlevaLoQueSeEscribio() {
        val p = MensajesClaude.pregunta(asunto)
        assertTrue(p.contains("The father stopped paying support"))
        assertTrue(p.contains("Estado: Jalisco"))
        assertFalse(p.contains("Etapa del asunto"))
        assertTrue(p.contains("No cites de memoria"))
        assertFalse("sin sangrías sobrantes", p.lines().any { it.startsWith("    ") })
    }

    private val b = BusquedaSugerida(false, "daño moral", materia = MateriaSugerida.CIVIL)
    private fun tesis(n: Long, largo: Int = 40) = Tesis(registro = n, rubro = "<b>RUBRO $n</b>", texto = "palabra ".repeat(largo), tipo = "Jurisprudencia")

    @Test
    fun losResultadosLlevanDatosVerificablesSinRepetir() {
        val s = Sentencia(40000001, 3, 1, "123/2024", "Amparo Directo", "Tribunal de prueba", "", materia = "Civil", fecha = "12-03-2024", tema = "Alimentos", sintesis = "Se concede", fragmentos = listOf("la <em>pensión</em>"))
        val r = MensajesClaude.resultados(
            asunto,
            listOf(
                b to HallazgosClaude(50, tesis = listOf(tesis(1), tesis(2))),
                b.copy(frase = "otra") to HallazgosClaude(1, tesis = listOf(tesis(2))),
                BusquedaSugerida(true, "pensión") to HallazgosClaude(1, sentencias = listOf(s)),
                b.copy(frase = "nada") to HallazgosClaude(0)
            )
        )
        assertEquals(3, r.incluidos)
        assertEquals(3, r.disponibles)
        assertEquals(1, Regex("registro 2\n").findAll(r.texto).count())
        listOf(
            "RUBRO 1\n", "https://sjf2.scjn.gob.mx/detalle/tesis/1", "Amparo Directo 123/2024, NEUN 40000001", "12 de marzo de 2024",
            "la pensión", "«nada» en tesis, materia Civil · 0 resultados", "MI SITUACIÓN", "· 50 resultados"
        ).forEach { assertTrue(it, r.texto.contains(it)) }
        assertTrue(MensajesClaude.esPropio(r.texto))
    }

    @Test
    fun siNoCabeTodoCadaBusquedaConservaLosPrimeros() {
        val h = (0 until 12).map { i -> b.copy(frase = "frase $i") to HallazgosClaude(9, tesis = (1..6).map { tesis(i * 10L + it, 400) }) }
        val r = MensajesClaude.resultados(asunto, h)
        assertEquals(72, r.disponibles)
        assertTrue(r.incluidos in 12 until 72)
        assertTrue(r.texto.length < 60_000)
        (0 until 12).forEach { assertTrue(r.texto.contains("registro ${it * 10 + 1}\n")) }
    }

    @Test
    fun seConservaEntreSesiones() {
        val lista = listOf(b, BusquedaSugerida(true, "x y", ModoTexto.CERCANAS, null, "motivo"))
        assertEquals(asunto to lista, asuntoDeJson(asuntoAJson(asunto, lista)))
        assertEquals(AsuntoClaude() to emptyList<BusquedaSugerida>(), asuntoDeJson("basura"))
    }
}
