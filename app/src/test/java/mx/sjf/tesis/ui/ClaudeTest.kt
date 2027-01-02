package mx.sjf.tesis.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.sjf.tesis.MainActivity
import mx.sjf.tesis.data.model.AsuntoClaude
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.SearchResponse
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.remote.sise.SesionSise
import mx.sjf.tesis.data.remote.sise.TransporteDePrueba
import mx.sjf.tesis.data.util.AbrirClaude
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.ClaudeViewModel
import mx.sjf.tesis.viewmodel.SentenciasViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** Ida y vuelta con la app de Claude, con los dos buscadores simulados. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ClaudeTest {
    private val sitio = TransporteDePrueba()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private var tesisFalla = false
    private val materias = mutableListOf<String?>()

    @get:Rule(order = 0) val fabrica = FabricaDeViewModelsLimpia()
    @get:Rule(order = 1) val fuentes = object : ExternalResource() {
        private val original = ClaudeViewModel.buscadorDeTesis
        override fun before() {
            SentenciasViewModel.fabricaDeTransporte = { sitio }
            ClaudeViewModel.buscadorDeTesis = { frase, materia ->
                materias += materia
                if (tesisFalla) throw IOException("sin red")
                SearchResponse(listOf(Tesis(registro = 2000001, rubro = "ALIMENTOS. $frase", texto = "Texto de prueba")), 41, 3, 0)
            }
        }
        override fun after() {
            SentenciasViewModel.fabricaDeTransporte = ::SesionSise
            ClaudeViewModel.buscadorDeTesis = original
        }
    }
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()

    private val vm get() = ViewModelProvider(rule.activity)[ClaudeViewModel::class.java]
    private val sentencias get() = ViewModelProvider(rule.activity)[SentenciasViewModel::class.java]
    private val respuesta = "Listo:\n```\nTESIS | presunción alimentaria | EXACTA | Civil | Uno\nSENTENCIAS | pensión alimenticia | EXACTA | Civil | Dos\n```"

    private fun abrir() {
        rule.onNodeWithText("Preguntar a Claude").performClick()
        rule.waitForIdle()
    }

    private fun pegar(texto: String) {
        rule.runOnUiThread { AbrirClaude.copiar(rule.activity, texto) }
        rule.onNodeWithText("Pegar respuesta de Claude").performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun buscarTodas() {
        rule.onNodeWithText("Buscar todas").performClick()
        rule.waitUntil(5_000) { !vm.estado.value.buscando }
        rule.waitForIdle()
    }

    private fun enviado(): Intent = shadowOf(app).nextStartedActivity

    @Test
    fun recorridoCompleto() {
        abrir()
        rule.onNodeWithText("Abrir Claude").performClick()
        rule.waitForIdle()
        assertNull("sin describir el asunto no se envía nada", shadowOf(app).nextStartedActivity)

        rule.runOnUiThread { vm.escribir(AsuntoClaude("Dejó de pagar la pensión")) }
        rule.onNodeWithText("Abrir Claude").performClick()
        rule.waitForIdle()
        val pregunta = enviado()
        assertEquals(AbrirClaude.PAQUETE, pregunta.`package`)
        assertTrue(pregunta.getStringExtra(Intent.EXTRA_TEXT)!!.contains("Dejó de pagar la pensión"))

        // El portapapeles aún tiene la pregunta.
        rule.onNodeWithText("Pegar respuesta de Claude").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(vm.estado.value.busquedas.isEmpty())
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Ese es el texto que enviaste", substring = true).fetchSemanticsNodes().isNotEmpty() }

        pegar(respuesta)
        assertEquals(2, vm.estado.value.busquedas.size)
        buscarTodas()
        assertEquals(listOf<String?>("Civil"), materias)
        rule.onNodeWithText("41 resultados").assertExists()

        rule.onNodeWithText("Enviar resultados a Claude").performClick()
        rule.waitForIdle()
        val texto = enviado().getStringExtra(Intent.EXTRA_TEXT)!!
        listOf("Dejó de pagar la pensión", "registro 2000001", "NEUN 40000001", TransporteDePrueba.SINTESIS).forEach { assertTrue(it, texto.contains(it)) }

        // Una segunda ronda se suma y conserva lo ya encontrado.
        pegar("SENTENCIAS | deudor alimentario | EXACTA | Civil | Tres\n$respuesta")
        assertEquals(3, vm.estado.value.busquedas.size)
        assertEquals(1, vm.estado.value.pendientes)
    }

    @Test
    fun verUnaBusquedaYVolverALaLista() {
        abrir()
        pegar(respuesta)
        rule.onNodeWithText("pensión alimenticia").performScrollTo().performClick()
        rule.waitUntil(5_000) { sentencias.estado.value.resultados.isNotEmpty() }
        rule.waitForIdle()
        assertFalse(vm.estado.value.visible)
        rule.onNode(hasText("Sentencias")).assertIsSelected()
        assertEquals("pensión alimenticia", sentencias.estado.value.consulta.texto)

        fun atras() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
        atras()
        assertTrue("vuelve a la lista", vm.estado.value.visible)
        rule.runOnUiThread { vm.cerrar() }
        rule.waitForIdle()
        atras()
        assertFalse(vm.estado.value.visible)
        assertFalse("y luego al inicio", sentencias.estado.value.buscado)
    }

    @Test
    fun sinFraseExactaPruebaLasPalabrasCercanas() {
        sitio.total = 0
        abrir()
        pegar("SENTENCIAS | daño moral | EXACTA | Civil | x")
        buscarTodas()
        val modos = sitio.cuerpos("buscar").map { it.getJSONObject("FiltrosPrimarios").getJSONObject("Contenido").getInt("CondicionOperador") }
        assertEquals(listOf(ModoTexto.FRASE.codigo, ModoTexto.CERCANAS.codigo), modos)
        rule.onNodeWithText("Pedir otras búsquedas").assertExists()
    }

    @Test
    fun siUnaFallaLasDemasSiguenYSePuedeRepetir() {
        tesisFalla = true
        abrir()
        pegar(respuesta)
        buscarTodas()
        assertTrue(vm.estado.value.busquedas[0].hallazgos is Carga.Error)
        assertTrue(vm.estado.value.busquedas[1].hallazgos is Carga.Listo)
        rule.onNodeWithText("Enviar lo encontrado a Claude").assertExists()
        tesisFalla = false
        rule.onNodeWithText("Buscar la que falta").performClick()
        rule.waitUntil(5_000) { vm.estado.value.pendientes == 0 && !vm.estado.value.buscando }
        rule.waitForIdle()
        rule.onNodeWithText("Enviar resultados a Claude").assertExists()
    }

    @Test
    fun sinLaAppDeClaudeAbreElSitio() {
        shadowOf(app).checkActivities(true)
        val sitioClaude = Intent(Intent.ACTION_VIEW, Uri.parse(AbrirClaude.SITIO))
        shadowOf(app.packageManager).addResolveInfoForIntent(sitioClaude, android.content.pm.ResolveInfo().apply {
            activityInfo = android.content.pm.ActivityInfo().apply { packageName = "navegador"; name = "Inicio" }
        })
        assertEquals(AbrirClaude.Destino.NAVEGADOR, AbrirClaude.enviar(rule.activity, "hola"))
        assertEquals(AbrirClaude.SITIO, enviado().dataString)
        assertEquals("hola", AbrirClaude.portapapeles(rule.activity))
    }

    @Test
    fun unaRespuestaCompartidaAbreLaListaYOtroTextoSeBusca() {
        rule.runOnUiThread { assertFalse(vm.recibirCompartido("pensión alimenticia")) }
        assertFalse(vm.estado.value.visible)
        rule.runOnUiThread { assertTrue(vm.recibirCompartido(respuesta)) }
        rule.waitForIdle()
        rule.onNodeWithText("3. Búsquedas").assertExists()
    }

    @Test
    fun seConservaFueraDeLosRespaldosYSePuedeBorrar() {
        val archivo = File(app.noBackupFilesDir, "asunto_claude.json")
        abrir()
        rule.runOnUiThread { vm.escribir(AsuntoClaude("Dejó de pagar")) }
        assertTrue(archivo.readText().contains("Dejó de pagar"))
        rule.waitForIdle()
        rule.onNodeWithText("Borrar").performClick()
        rule.waitForIdle()
        assertFalse(archivo.exists())
        assertTrue(vm.estado.value.asunto.vacio)
        rule.onNodeWithText("Deshacer").performClick()
        rule.waitForIdle()
        assertEquals("Dejó de pagar", vm.estado.value.asunto.hechos)
    }
}
