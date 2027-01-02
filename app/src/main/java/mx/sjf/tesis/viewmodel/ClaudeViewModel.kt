package mx.sjf.tesis.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.sjf.tesis.core.NetLog
import mx.sjf.tesis.data.model.AsuntoClaude
import mx.sjf.tesis.data.model.BusquedaSugerida
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.HallazgosClaude
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.PaginaSentencias
import mx.sjf.tesis.data.model.SearchResponse
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.asuntoAJson
import mx.sjf.tesis.data.model.asuntoDeJson
import mx.sjf.tesis.data.remote.SjfApi
import mx.sjf.tesis.data.util.MensajesClaude
import java.io.File

/** Una búsqueda sugerida y lo que encontró (null si aún no se hace). */
data class RenglonClaude(val busqueda: BusquedaSugerida, val hallazgos: Carga<HallazgosClaude>? = null)

data class EstadoClaude(
    val visible: Boolean = false,
    val asunto: AsuntoClaude = AsuntoClaude(),
    val busquedas: List<RenglonClaude> = emptyList(),
    val buscando: Boolean = false,
    /** Los resultados en pantalla salieron de esta lista: «atrás» vuelve a ella. */
    val enResultados: Boolean = false
) {
    val hechas: List<Pair<BusquedaSugerida, HallazgosClaude>>
        get() = busquedas.mapNotNull { r -> (r.hallazgos as? Carga.Listo)?.let { r.busqueda to it.dato } }
    val pendientes: Int get() = busquedas.count { it.hallazgos !is Carga.Listo }
    val hayHallazgos: Boolean get() = hechas.any { it.second.total > 0 }
}

/**
 * «Preguntar a Claude»: el usuario describe su asunto, Claude (en su propia
 * app y con la cuenta del usuario) propone búsquedas, y aquí se hacen todas
 * y se reúnen los resultados para devolvérselos.
 */
class ClaudeViewModel(app: Application) : AndroidViewModel(app) {

    /** Fuera de las copias de seguridad: la descripción de un asunto es confidencial. */
    private val archivo = File(app.noBackupFilesDir, "asunto_claude.json")

    private val _estado = MutableStateFlow(
        asuntoDeJson(runCatching { archivo.readText() }.getOrDefault("")).let { (a, b) -> EstadoClaude(asunto = a, busquedas = b.map { RenglonClaude(it) }) }
    )
    val estado = _estado.asStateFlow()

    private val _mensajes = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)
    val mensajes = _mensajes.asSharedFlow()

    private var trabajo: Job? = null

    fun avisar(texto: String, etiqueta: String? = null, accion: UiAction? = null) {
        _mensajes.tryEmit(UiMessage(texto, etiqueta, accion))
    }

    private fun conservar() {
        val e = _estado.value
        runCatching {
            if (e.asunto.vacio && e.busquedas.isEmpty()) archivo.delete()
            else archivo.writeText(asuntoAJson(e.asunto, e.busquedas.map { it.busqueda }))
        }
    }

    fun abrir() = _estado.update { it.copy(visible = true, enResultados = false) }
    fun cerrar() = _estado.update { it.copy(visible = false) }

    /** Cierra la lista para mostrar los resultados de una de sus búsquedas. */
    fun verResultados() = _estado.update { it.copy(visible = false, enResultados = true) }
    fun olvidarOrigen() = _estado.update { it.copy(enResultados = false) }

    fun escribir(a: AsuntoClaude) { _estado.update { it.copy(asunto = a) }; conservar() }

    fun borrar() {
        detener()
        val antes = _estado.value
        _estado.update { EstadoClaude(visible = it.visible) }
        conservar()
        avisar("Asunto borrado de este teléfono", "Deshacer", UiAction.Undo {
            _estado.update { antes.copy(visible = it.visible, buscando = false) }
            conservar()
        })
    }

    // ── Respuesta ──

    /** Toma las búsquedas de una respuesta de Claude. Las nuevas se suman a las que ya había. */
    fun recibir(texto: String): Boolean {
        val nuevas = MensajesClaude.busquedas(texto)
        if (nuevas.isEmpty()) {
            avisar(
                when {
                    texto.isBlank() -> "No hay nada copiado. En Claude, copia la respuesta completa."
                    MensajesClaude.esPropio(texto) -> "Ese es el texto que enviaste. En Claude, copia la respuesta."
                    else -> "No se encontró la lista de búsquedas. Si Claude te hizo preguntas, contéstalas primero y copia su siguiente respuesta."
                }
            )
            return false
        }
        val conocidas = _estado.value.busquedas.map { it.busqueda.clave }.toSet()
        val porAgregar = nuevas.filterNot { it.clave in conocidas }
        _estado.update { it.copy(busquedas = it.busquedas + porAgregar.map { b -> RenglonClaude(b) }) }
        conservar()
        avisar(
            when (porAgregar.size) {
                0 -> "Esas búsquedas ya están en la lista"
                1 -> "Se agregó 1 búsqueda"
                else -> "Se agregaron ${porAgregar.size} búsquedas"
            }
        )
        return true
    }

    /** Texto compartido desde otra app: true si era una lista de búsquedas y se mostró. */
    fun recibirCompartido(texto: String): Boolean {
        if (MensajesClaude.busquedas(texto).isEmpty()) return false
        abrir()
        return recibir(texto)
    }

    fun quitar(b: BusquedaSugerida) {
        _estado.update { e -> e.copy(busquedas = e.busquedas.filterNot { it.busqueda.clave == b.clave }) }
        conservar()
    }

    // ── Búsquedas ──

    private fun anotar(b: BusquedaSugerida, h: Carga<HallazgosClaude>?) = _estado.update { e ->
        e.copy(busquedas = e.busquedas.map { if (it.busqueda.clave == b.clave) it.copy(hallazgos = h) else it })
    }

    /** Hace las búsquedas que faltan, de una en una para no saturar los sitios oficiales. */
    fun buscarTodas(sentencias: FuenteSentencias) {
        if (_estado.value.buscando) return
        _estado.update { it.copy(buscando = true) }
        trabajo = viewModelScope.launch {
            try {
                var completas = MAX_SINTESIS
                _estado.value.busquedas.filter { it.hallazgos !is Carga.Listo }.forEach { r ->
                    val b = r.busqueda
                    anotar(b, Carga.Cargando)
                    val h = try {
                        Carga.Listo(
                            if (!b.enSentencias) enTesis(b)
                            else enSentencias(b, sentencias, minOf(completas, SINTESIS_POR_BUSQUEDA)).also { completas -= minOf(it.sentencias.size, SINTESIS_POR_BUSQUEDA) }
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        NetLog.log("Claude: búsqueda sugerida ✗ ${e.message}")
                        Carga.Error("No se pudo buscar")
                    }
                    anotar(b, h)
                }
                val e = _estado.value
                if (e.pendientes > 0) avisar("${e.pendientes} de ${e.busquedas.size} búsquedas no se pudieron hacer")
                else if (!e.hayHallazgos) avisar("Ninguna búsqueda tuvo resultados. Pídele a Claude frases más generales.")
            } finally {
                // Lo que quedó a medias por detenerse vuelve a estar pendiente.
                _estado.update { e ->
                    e.copy(buscando = false, busquedas = e.busquedas.map { if (it.hallazgos is Carga.Cargando) it.copy(hallazgos = null) else it })
                }
            }
        }
    }

    fun detener() { trabajo?.cancel() }

    private suspend fun enTesis(b: BusquedaSugerida): HallazgosClaude {
        val r = buscadorDeTesis(b.frase, b.materiaAplicada)
        return HallazgosClaude(r.totalElements, tesis = r.documents.take(POR_BUSQUEDA), modo = b.modo)
    }

    private suspend fun enSentencias(b: BusquedaSugerida, fuente: FuenteSentencias, completas: Int): HallazgosClaude {
        var modo = b.modo
        var r = fuente.consultar(b.consulta(modo))
        if (r.total == 0 && modo == ModoTexto.FRASE && ' ' in b.frase) {
            modo = ModoTexto.CERCANAS
            r = fuente.consultar(b.consulta(modo))
        }
        // El listado trae la síntesis recortada; para los primeros se pide completa.
        val lista = r.sentencias.take(POR_BUSQUEDA).mapIndexed { i, s ->
            if (i >= completas) s else fuente.conSintesisCompleta(s)
        }
        return HallazgosClaude(r.total, sentencias = lista, modo = modo)
    }

    /** Consulta de sentencias; la da [SentenciasViewModel], que tiene la sesión con el sitio. */
    interface FuenteSentencias {
        suspend fun consultar(c: ConsultaSentencias): PaginaSentencias
        suspend fun conSintesisCompleta(s: Sentencia): Sentencia
    }

    companion object {
        private const val POR_BUSQUEDA = 6
        private const val SINTESIS_POR_BUSQUEDA = 3
        private const val MAX_SINTESIS = 18

        /** Las pruebas ponen aquí resultados fijos. */
        var buscadorDeTesis: suspend (String, String?) -> SearchResponse = { frase, materia -> SjfApi.search(frase, null, materia, 0) }
    }
}
