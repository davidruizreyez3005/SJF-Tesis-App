package mx.sjf.tesis.ui

import android.webkit.WebView
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.sjf.tesis.MainActivity
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.remote.sise.SesionSise
import mx.sjf.tesis.data.remote.sise.TransporteDePrueba
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.EstadoDocumento
import mx.sjf.tesis.viewmodel.SentenciasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Recorrido de la búsqueda de sentencias, con un servicio simulado y datos inventados. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class SentenciasTest {
    private val sitio = TransporteDePrueba()

    @get:Rule(order = 0) val fabrica = FabricaDeViewModelsLimpia()
    @get:Rule(order = 1) val transporte = object : ExternalResource() {
        override fun before() { SentenciasViewModel.fabricaDeTransporte = { sitio } }
        override fun after() { SentenciasViewModel.fabricaDeTransporte = ::SesionSise }
    }
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()

    private val vm get() = ViewModelProvider(rule.activity)[SentenciasViewModel::class.java]

    private fun entrar() {
        rule.onNodeWithText("Sentencias").performClick()
        rule.waitForIdle()
    }

    private fun buscar(texto: String) {
        rule.onNodeWithText("Tema o expediente").performTextInput(texto)
        rule.onAllNodesWithText("Buscar").onFirst().performClick()
        rule.waitUntil(5_000) { !vm.estado.value.cargando && vm.estado.value.buscado }
        rule.waitForIdle()
    }

    private fun atras() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun noSeConectaSinEntrarASentencias() {
        rule.waitForIdle()
        assertTrue(sitio.pedidos.isEmpty())
    }

    @Test
    fun buscaYAbreElExpediente() {
        entrar()
        buscar("pensión alimenticia")
        rule.onNodeWithText("60 sentencias").assertExists()
        rule.onNodeWithText("100/2024").performClick()
        rule.waitUntil(5_000) { vm.detalle.value?.registro is Carga.Listo && vm.detalle.value?.resoluciones is Carga.Listo }
        rule.onNodeWithText("Síntesis").assertExists()
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Coincidencias con tu búsqueda"))
        rule.onNodeWithText("NEUN 40000001").assertExists()
        rule.runOnUiThread { vm.cerrarDetalle() }
        rule.waitForIdle()
        assertNull(vm.detalle.value)
    }

    @Test
    fun sigueCargandoPaginasSinRepetir() {
        entrar()
        buscar("amparo")
        repeat(3) {
            rule.runOnUiThread { vm.cargarMas() }
            rule.waitUntil(5_000) { !vm.estado.value.cargandoMas }
        }
        assertEquals(60, vm.estado.value.resultados.size)
        assertFalse(vm.estado.value.hayMas)
        assertEquals(listOf(1, 2, 3), sitio.cuerpos("buscar").map { it.getJSONObject("Paginate").getInt("page") })
    }

    @Test
    fun losFiltrosSeAplicanYSeLimpian() {
        entrar()
        rule.onNodeWithText("Materia").performClick()
        rule.waitUntil(5_000) { vm.edicion.value?.opciones is Carga.Listo }
        rule.onNodeWithText("Penal").performClick()
        rule.onNodeWithText("Ver sentencias").performClick()
        rule.waitUntil(5_000) { vm.estado.value.resultados.isNotEmpty() }
        assertEquals(setOf("Penal"), vm.estado.value.consulta.filtros[CampoSise.MATERIA])
        assertNull(vm.edicion.value)
        rule.onNodeWithText("Filtros · 1").assertExists()
        rule.onNodeWithText("Limpiar").performClick()
        rule.waitForIdle()
        assertEquals(0, vm.estado.value.consulta.cuantosFiltros)
        assertFalse(vm.estado.value.buscado)
    }

    @Test
    fun sinResultadosOfreceBuscarLasPalabrasCercanas() {
        sitio.total = 0
        entrar()
        buscar("daño moral")
        sitio.total = 3
        rule.onNodeWithText("Buscar las palabras cercanas").performScrollTo().performClick()
        rule.waitUntil(5_000) { vm.estado.value.resultados.size == 3 }
        assertEquals(ModoTexto.CERCANAS, vm.estado.value.consulta.modo)
    }

    @Test
    fun unErrorSePuedeReintentar() {
        sitio.fallas["buscar"] = 500
        entrar()
        buscar("amparo")
        rule.onNodeWithText("No se pudo buscar").assertExists()
        sitio.fallas.clear()
        rule.onNodeWithText("Reintentar").performScrollTo().performClick()
        rule.waitUntil(5_000) { vm.estado.value.resultados.isNotEmpty() }
    }

    @Test
    fun atrasVuelveAlInicioDeSentencias() {
        entrar()
        buscar("amparo")
        atras()
        assertFalse(vm.estado.value.buscado)
        assertTrue(vm.activa.value)
        rule.onNode(hasText("Sentencias")).assertIsSelected()
        assertFalse(rule.activity.isFinishing)
    }

    @Test
    fun guardarLaMuestraEnGuardadas() {
        entrar()
        buscar("amparo")
        rule.runOnUiThread { vm.alternarGuardada(vm.estado.value.resultados.first()) }
        rule.onNodeWithText("Guardadas").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("1 sentencia con su síntesis").assertExists()
        rule.onNodeWithContentDescription("Quitar de Guardadas").performClick()
        rule.waitForIdle()
        assertTrue(vm.guardadas.value.isEmpty())
    }

    @Test
    fun pideElRenglonCorrectoDelListado() {
        entrar()
        buscar("amparo")
        val s = vm.estado.value.resultados.first()
        rule.runOnUiThread { vm.abrir(s) }
        rule.waitUntil(5_000) { vm.detalle.value?.resoluciones is Carga.Listo }
        rule.runOnUiThread { vm.obtenerSentencia(s) }
        rule.waitUntil(5_000) { sitio.posicionPedida != null }
        // SintesisOrden 3, NumeroOrden 1 es el segundo renglón del listado.
        assertEquals(1, sitio.posicionPedida)
        assertNotNull(vm.detalle.value)
    }

    @Test
    fun laPaginaOficialPasaAlFrenteSoloCuandoHaceFalta() {
        val pagina = WebView(rule.activity)
        sitio.pideAyuda = true
        entrar()
        buscar("amparo")
        rule.runOnUiThread { sitio.vista.value = pagina }
        rule.waitForIdle()
        assertNotNull("queda puesta detrás de la app", pagina.parent)
        assertFalse(pagina.isFocusable)
        rule.onNodeWithText("100/2024").performClick()
        rule.waitUntil(5_000) { vm.detalle.value?.resoluciones is Carga.Listo }

        rule.onNodeWithText("Sentencia").performClick()
        rule.waitUntil(5_000) { vm.documento.value is EstadoDocumento.EnElSitio }
        rule.onNodeWithText("toca el ícono de descarga", substring = true).assertExists()
        rule.onNodeWithText("Síntesis").assertDoesNotExist()
        assertTrue(pagina.isFocusable)

        atras()   // vuelve al detalle, sin salir ni perder la búsqueda
        assertEquals(EstadoDocumento.Ninguno, vm.documento.value)
        rule.onNodeWithText("Síntesis").assertExists()
        assertFalse(pagina.isFocusable)
    }
}
