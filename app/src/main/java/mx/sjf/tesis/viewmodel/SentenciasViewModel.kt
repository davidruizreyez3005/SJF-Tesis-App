package mx.sjf.tesis.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.sjf.tesis.core.NetLog
import mx.sjf.tesis.data.local.SentenciasStore
import mx.sjf.tesis.data.model.Acuerdo
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.DocumentoSise
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.OpcionSise
import mx.sjf.tesis.data.model.OrdenSentencias
import mx.sjf.tesis.data.model.PaginaSentencias
import mx.sjf.tesis.data.model.Resolucion
import mx.sjf.tesis.data.model.SeccionRegistro
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.fechaSiseLarga
import mx.sjf.tesis.data.remote.sise.DescargaSise
import mx.sjf.tesis.data.remote.sise.FormatoSentencia
import mx.sjf.tesis.data.remote.sise.SesionSise
import mx.sjf.tesis.data.remote.sise.SiseApi
import mx.sjf.tesis.data.remote.sise.SiseException
import mx.sjf.tesis.data.remote.sise.TransporteSise
import mx.sjf.tesis.data.util.PdfStorage

/** Un dato que se pide a la red. */
sealed interface Carga<out T> {
    data object Cargando : Carga<Nothing>
    data class Listo<T>(val dato: T) : Carga<T>
    data class Error(val mensaje: String) : Carga<Nothing>
}

data class EstadoSentencias(
    /** Texto del buscador; pasa a [consulta] al buscar. */
    val texto: String = "",
    val consulta: ConsultaSentencias = ConsultaSentencias(),
    val resultados: List<Sentencia> = emptyList(),
    val total: Int = 0,
    val pagina: Int = 0,
    val paginas: Int = 0,
    val cargando: Boolean = false,
    val cargandoMas: Boolean = false,
    val buscado: Boolean = false,
    val error: String? = null,
    /** Cambia con cada búsqueda nueva: la lista vuelve al inicio. */
    val idBusqueda: Int = 0
) {
    val hayMas: Boolean get() = pagina in 1 until paginas
}

/** Filtros a medio elegir, con las opciones que quedan para cada uno. */
data class EdicionFiltros(
    val consulta: ConsultaSentencias,
    val opciones: Carga<Map<CampoSise, List<OpcionSise>>> = Carga.Cargando,
    /** Filtro con que se abrió, o null para la lista completa. */
    val campo: CampoSise? = null
)

data class DetalleSentencia(
    val sentencia: Sentencia,
    val sintesis: Carga<String> = Carga.Cargando,
    val resoluciones: Carga<List<Resolucion>> = Carga.Cargando,
    val registro: Carga<List<SeccionRegistro>> = Carga.Cargando,
    /** null hasta que el usuario los pide. */
    val acuerdos: Carga<List<Acuerdo>>? = null,
    val paginaAcuerdos: Int = 0,
    val paginasAcuerdos: Int = 0,
    val cargandoMasAcuerdos: Boolean = false
)

/** Avance de la versión pública que se está obteniendo. */
sealed interface EstadoDocumento {
    data object Ninguno : EstadoDocumento
    data class Buscando(val id: String) : EstadoDocumento
    /** La página oficial está a la vista para que el usuario toque el botón de la sentencia. */
    data class EnElSitio(val id: String, val titulo: String) : EstadoDocumento
    data class Descargando(val id: String) : EstadoDocumento
}

/** Búsqueda de sentencias en el Buscador de Sentencias (SISE) del Poder Judicial de la Federación. */
class SentenciasViewModel(app: Application) : AndroidViewModel(app), ClaudeViewModel.FuenteSentencias {

    private val transporte: TransporteSise = fabricaDeTransporte(app)
    private val api = SiseApi(transporte)
    private val store = SentenciasStore(app)

    val vista = transporte.vista
    val guardadas = store.guardadas
    val recientes = store.recientes

    private val _activa = MutableStateFlow(false)
    /** True si la pestaña «Buscar» muestra sentencias y no tesis. */
    val activa = _activa.asStateFlow()

    private val _estado = MutableStateFlow(EstadoSentencias())
    val estado = _estado.asStateFlow()

    private val _edicion = MutableStateFlow<EdicionFiltros?>(null)
    val edicion = _edicion.asStateFlow()

    private val _detalle = MutableStateFlow<DetalleSentencia?>(null)
    val detalle = _detalle.asStateFlow()

    private val _documento = MutableStateFlow<EstadoDocumento>(EstadoDocumento.Ninguno)
    val documento = _documento.asStateFlow()

    private val _totalRegistradas = MutableStateFlow("")
    val totalRegistradas = _totalRegistradas.asStateFlow()

    private val _mensajes = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)
    val mensajes = _mensajes.asSharedFlow()

    private var busqueda: Job? = null
    private var opciones: Job? = null
    private var carga: Job? = null
    private var descarga: Job? = null
    private var total: Job? = null

    fun avisar(texto: String, etiqueta: String? = null, accion: UiAction? = null) {
        _mensajes.tryEmit(UiMessage(texto, etiqueta, accion))
    }

    fun usarContexto(c: android.content.Context?) { (transporte as? SesionSise)?.usarContexto(c) }

    private fun mensaje(e: Exception): String =
        (e as? SiseException)?.message ?: "No se pudo completar la consulta. Inténtalo de nuevo."

    private suspend fun <T> cargar(que: String, bloque: suspend () -> T): Carga<T> = try {
        Carga.Listo(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        NetLog.log("Sentencias: $que ✗ ${e.message}")
        Carga.Error(mensaje(e))
    }

    // ── Fuente ──

    fun mostrar(activa: Boolean) {
        _activa.value = activa
        if (activa) conectar()
    }

    /** Abre la sesión con el sitio desde que se entra, para que la primera búsqueda no espere. */
    private fun conectar() {
        if (_totalRegistradas.value.isNotEmpty() || total?.isActive == true) return
        total = viewModelScope.launch {
            (cargar("total") { api.totalRegistradas() } as? Carga.Listo)?.let { _totalRegistradas.value = it.dato }
        }
    }

    // ── Búsqueda ──

    fun escribir(texto: String) = _estado.update { it.copy(texto = texto) }

    fun buscar(texto: String = _estado.value.texto) {
        _estado.update { it.copy(texto = texto) }
        lanzar(_estado.value.consulta.copy(texto = texto.trim()))
    }

    /** Muestra los resultados de una consulta ya armada. */
    fun buscar(c: ConsultaSentencias) = lanzar(c)

    override suspend fun consultar(c: ConsultaSentencias): PaginaSentencias = api.buscar(c)

    override suspend fun conSintesisCompleta(s: Sentencia): Sentencia =
        (cargar("síntesis") { api.sintesis(s.neun, s.sintesisOrden) } as? Carga.Listo)?.dato
            ?.takeIf { it.isNotBlank() }?.let { s.copy(sintesis = it) } ?: s

    fun cambiarModo(modo: ModoTexto) {
        val c = _estado.value.consulta.copy(modo = modo)
        if (_estado.value.buscado && c.texto.isNotBlank()) lanzar(c) else _estado.update { it.copy(consulta = c) }
    }

    fun ordenar(orden: OrdenSentencias) {
        if (orden != _estado.value.consulta.orden) lanzar(_estado.value.consulta.copy(orden = orden))
    }

    fun reintentar() = lanzar(_estado.value.consulta)

    private fun lanzar(c: ConsultaSentencias) {
        if (c.vacia) {
            avisar("Escribe qué buscas o elige un filtro")
            _estado.update { it.copy(consulta = c, buscado = false, resultados = emptyList(), error = null) }
            return
        }
        if (c.texto.isNotBlank()) store.anotar(c.texto)
        busqueda?.cancel()
        _estado.update {
            it.copy(
                texto = c.texto, consulta = c, cargando = true, cargandoMas = false, buscado = true, error = null,
                resultados = emptyList(), total = 0, pagina = 0, paginas = 0, idBusqueda = it.idBusqueda + 1
            )
        }
        busqueda = viewModelScope.launch {
            when (val r = cargar("búsqueda") { api.buscar(c) }) {
                is Carga.Listo -> _estado.update {
                    it.copy(
                        cargando = false, resultados = r.dato.sentencias.distinctBy(Sentencia::id),
                        total = r.dato.total, pagina = 1, paginas = r.dato.paginas
                    )
                }
                is Carga.Error -> _estado.update { it.copy(cargando = false, error = r.mensaje) }
                Carga.Cargando -> Unit
            }
        }
    }

    fun cargarMas() {
        val e = _estado.value
        if (e.cargando || e.cargandoMas || !e.hayMas) return
        _estado.update { it.copy(cargandoMas = true) }
        busqueda = viewModelScope.launch {
            when (val r = cargar("página ${e.pagina + 1}") { api.buscar(e.consulta, e.pagina + 1) }) {
                is Carga.Listo -> _estado.update {
                    it.copy(
                        cargandoMas = false, pagina = e.pagina + 1, paginas = maxOf(r.dato.paginas, e.pagina + 1),
                        resultados = (it.resultados + r.dato.sentencias).distinctBy(Sentencia::id)
                    )
                }
                else -> {
                    _estado.update { it.copy(cargandoMas = false) }
                    avisar("No fue posible cargar más resultados")
                }
            }
        }
    }

    /** Limpia la búsqueda y los filtros, y cancela lo que esté en curso. */
    fun volverAlInicio() {
        busqueda?.cancel()
        _estado.update { EstadoSentencias(idBusqueda = it.idBusqueda + 1) }
    }

    // ── Filtros ──

    fun abrirFiltros(campo: CampoSise? = null) {
        _edicion.value = EdicionFiltros(_estado.value.consulta.copy(texto = _estado.value.texto.trim()), campo = campo)
        pedirOpciones()
    }

    fun editarFiltros(c: ConsultaSentencias) {
        val antes = _edicion.value ?: return
        _edicion.value = antes.copy(consulta = c)
        // Cada selección reduce las opciones de los demás filtros.
        if (c.filtros != antes.consulta.filtros) pedirOpciones(espera = 350)
    }

    fun pedirOpciones(espera: Long = 0) {
        opciones?.cancel()
        opciones = viewModelScope.launch {
            delay(espera)
            val c = _edicion.value?.consulta ?: return@launch
            if (_edicion.value?.opciones !is Carga.Listo) _edicion.update { it?.copy(opciones = Carga.Cargando) }
            val r = cargar("opciones") { api.opciones(c) }
            _edicion.update { it?.copy(opciones = r) }
        }
    }

    fun cerrarFiltros() {
        opciones?.cancel()
        _edicion.value = null
    }

    fun aplicarFiltros() {
        val c = _edicion.value?.consulta ?: return
        cerrarFiltros()
        if (c.vacia) _estado.update { it.copy(consulta = c, buscado = false, resultados = emptyList(), error = null) }
        else lanzar(c)
    }

    fun quitarFiltros() {
        val c = _estado.value.consulta.sinFiltros()
        if (_estado.value.buscado && !c.vacia) lanzar(c)
        else _estado.update { it.copy(consulta = c, buscado = false, resultados = emptyList(), error = null) }
    }

    // ── Detalle ──

    fun abrir(s: Sentencia) {
        carga?.cancel()
        _detalle.value = DetalleSentencia(s)
        carga = viewModelScope.launch {
            launch {
                val r = cargar("síntesis") { api.sintesis(s.neun, s.sintesisOrden) }
                // Si el texto completo no llega, queda el del resultado.
                val texto = (r as? Carga.Listo)?.dato?.ifBlank { null }
                enDetalle(s) { it.copy(sintesis = if (texto == null && s.sintesis.isBlank()) r else Carga.Listo(texto ?: s.sintesis)) }
                if (texto != null) store.actualizar(s.copy(sintesis = texto, fragmentos = emptyList()))
            }
            launch { cargar("resoluciones") { api.resoluciones(s.neun) }.let { r -> enDetalle(s) { it.copy(resoluciones = r) } } }
            launch { cargar("registro") { api.registro(s.neun) }.let { r -> enDetalle(s) { it.copy(registro = r) } } }
        }
    }

    private fun enDetalle(s: Sentencia, cambio: (DetalleSentencia) -> DetalleSentencia) =
        _detalle.update { if (it?.sentencia?.id == s.id) cambio(it) else it }

    fun cerrarDetalle() {
        carga?.cancel()
        _detalle.value = null
    }

    /** Primera página de acuerdos, o la siguiente si ya hay. */
    fun cargarAcuerdos() {
        val d = _detalle.value ?: return
        if (d.acuerdos is Carga.Cargando || d.cargandoMasAcuerdos) return
        val previos = (d.acuerdos as? Carga.Listo)?.dato.orEmpty()
        val pagina = d.paginaAcuerdos + 1
        enDetalle(d.sentencia) {
            if (previos.isEmpty()) it.copy(acuerdos = Carga.Cargando) else it.copy(cargandoMasAcuerdos = true)
        }
        viewModelScope.launch {
            when (val r = cargar("acuerdos") { api.acuerdos(d.sentencia.neun, pagina) }) {
                is Carga.Listo -> enDetalle(d.sentencia) {
                    it.copy(
                        acuerdos = Carga.Listo(previos + r.dato.first), paginaAcuerdos = pagina,
                        paginasAcuerdos = r.dato.second, cargandoMasAcuerdos = false
                    )
                }
                is Carga.Error -> {
                    enDetalle(d.sentencia) { if (previos.isEmpty()) it.copy(acuerdos = r) else it.copy(cargandoMasAcuerdos = false) }
                    if (previos.isNotEmpty()) avisar(r.mensaje)
                }
                Carga.Cargando -> Unit
            }
        }
    }

    /** Trae el texto completo de un acuerdo que llegó recortado. */
    fun completarAcuerdo(a: Acuerdo) {
        val s = _detalle.value?.sentencia ?: return
        viewModelScope.launch {
            when (val r = cargar("acuerdo") { api.sintesis(s.neun, a.sintesisOrden) }) {
                is Carga.Listo -> if (r.dato.isNotBlank()) enDetalle(s) { d ->
                    val lista = (d.acuerdos as? Carga.Listo)?.dato ?: return@enDetalle d
                    d.copy(acuerdos = Carga.Listo(lista.map { if (it == a) it.copy(resumen = r.dato) else it }))
                }
                is Carga.Error -> avisar(r.mensaje)
                Carga.Cargando -> Unit
            }
        }
    }

    // ── Versión pública ──

    /**
     * Abre la versión pública de [s]: la ya descargada si sigue en el
     * teléfono; si no, la obtiene del sitio y la guarda en Descargas.
     */
    fun obtenerSentencia(s: Sentencia) {
        if (_documento.value != EstadoDocumento.Ninguno) { avisar("Espera a que termine la descarga en curso"); return }
        val app = getApplication<Application>()
        descarga = viewModelScope.launch {
            try {
                store.archivo(s.id)?.let { (uri, mime) ->
                    val existe = withContext(Dispatchers.IO) {
                        runCatching { app.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } ?: false }.getOrDefault(false)
                    }
                    if (existe) { _abrir.tryEmit(UiAction.OpenFile(uri, mime)); return@launch }
                    store.olvidarArchivo(s.id)
                }
                if (!PdfStorage.hasWritePermission(app)) {
                    avisar("Concede el permiso de almacenamiento para guardar archivos")
                    return@launch
                }
                _documento.value = EstadoDocumento.Buscando(s.id)
                val doc = if (s.esLaboral) DescargaSise.laboral(s.numeroOrden, api.paseLaboral()) else delSitio(s)
                _documento.value = EstadoDocumento.Descargando(s.id)
                guardarDocumento(app, s, doc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NetLog.log("Sentencia ${s.neun} ✗ ${e.message}")
                avisar(mensaje(e))
            } finally {
                _documento.value = EstadoDocumento.Ninguno
            }
        }
    }

    private val _abrir = MutableSharedFlow<UiAction.OpenFile>(extraBufferCapacity = 1)
    /** Archivos que se abren sin pasar por un aviso. */
    val abrirArchivo = _abrir.asSharedFlow()

    private suspend fun delSitio(s: Sentencia): DocumentoSise {
        val lista = (_detalle.value?.takeIf { it.sentencia.neun == s.neun }?.resoluciones as? Carga.Listo)?.dato
            ?: (cargar("resoluciones") { api.resoluciones(s.neun) } as? Carga.Listo)?.dato.orEmpty()
        val posicion = lista.indexOfFirst { it.sintesisOrden == s.sintesisOrden && it.numeroOrden == s.numeroOrden }
        return transporte.documento(s.neun, s.sintesisOrden, s.numeroOrden, posicion.takeIf { it >= 0 }) {
            val fecha = fechaSiseLarga(s.fecha)
            _documento.value = EstadoDocumento.EnElSitio(s.id, if (fecha.isBlank()) s.titulo else "${s.titulo} · $fecha")
        }
    }

    private suspend fun guardarDocumento(app: Application, s: Sentencia, doc: DocumentoSise) {
        val bytes = DescargaSise.bytes(doc)
        val formato = FormatoSentencia.de(bytes) ?: throw SiseException(0, "El sitio no entregó un documento que se pueda abrir")
        val uri = withContext(Dispatchers.IO) {
            PdfStorage.saveToPublicDocuments(app, nombreDeArchivo(s, formato.extension), formato.mime) { it.write(bytes) }.getOrThrow()
        }
        store.anotarArchivo(s.id, uri, formato.mime)
        avisar("Sentencia guardada en Descargas", "Abrir", UiAction.OpenFile(uri, formato.mime))
    }

    fun cancelarDocumento() {
        descarga?.cancel()
        _documento.value = EstadoDocumento.Ninguno
    }

    // ── Guardadas ──

    fun alternarGuardada(s: Sentencia) {
        val completa = _detalle.value?.takeIf { it.sentencia.id == s.id }
            ?.let { (it.sintesis as? Carga.Listo)?.dato }?.let { s.copy(sintesis = it) } ?: s
        val antes = guardadas.value
        if (store.alternar(completa.copy(fragmentos = emptyList()))) avisar("Sentencia guardada")
        else avisar("Sentencia quitada de Guardadas", "Deshacer", UiAction.Undo { store.guardar(antes) })
    }

    fun borrarRecientes() = store.borrarRecientes()

    override fun onCleared() = transporte.cerrar()

    companion object {
        /** Las pruebas ponen aquí un transporte con datos fijos. */
        var fabricaDeTransporte: (Application) -> TransporteSise = ::SesionSise

        /** «Sentencia_123-2024_40000001.pdf»; con varias en el expediente, también su número. */
        fun nombreDeArchivo(s: Sentencia, extension: String): String {
            val expediente = s.expediente.replace(Regex("[^0-9A-Za-z]+"), "-").trim('-')
            val cual = if (s.sintesisOrden > 0) "_${s.sintesisOrden}-${s.numeroOrden}" else ""
            return listOf("Sentencia", expediente, s.neun.toString()).filter { it.isNotBlank() }.joinToString("_") + "$cual.$extension"
        }
    }
}
