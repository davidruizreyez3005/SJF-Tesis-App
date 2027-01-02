package mx.sjf.tesis.ui.navigation

import mx.sjf.tesis.viewmodel.SentenciasViewModel
import mx.sjf.tesis.viewmodel.EstadoDocumento
import mx.sjf.tesis.ui.screens.sentencias.SitioOficial
import mx.sjf.tesis.ui.screens.sentencias.SentenciasScreen
import mx.sjf.tesis.ui.screens.sentencias.SelectorFuente
import mx.sjf.tesis.ui.screens.sentencias.FiltrosSentencias
import mx.sjf.tesis.ui.screens.sentencias.DetalleSentenciaScreen
import kotlinx.coroutines.flow.merge
import androidx.compose.ui.unit.sp
import mx.sjf.tesis.ui.components.Margen
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.data.model.BatchState
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.util.FileSharer
import mx.sjf.tesis.ui.components.PrimaryButton
import mx.sjf.tesis.ui.screens.batch.BatchActionSheet
import mx.sjf.tesis.ui.screens.citation.CitationDialog
import mx.sjf.tesis.ui.screens.debug.DebugPanel
import mx.sjf.tesis.ui.screens.detail.DetailSheet
import mx.sjf.tesis.ui.screens.lector.LectorDocumento
import mx.sjf.tesis.ui.screens.downloads.DownloadsScreen
import mx.sjf.tesis.ui.screens.history.HistoryScreen
import mx.sjf.tesis.ui.screens.saved.SavedScreen
import mx.sjf.tesis.ui.screens.search.SearchScreen
import mx.sjf.tesis.ui.screens.settings.SettingsScreen
import mx.sjf.tesis.ui.screens.claude.ClaudeScreen
import mx.sjf.tesis.ui.screens.claude.TarjetaClaude
import mx.sjf.tesis.viewmodel.AppViewModel
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.ClaudeViewModel
import mx.sjf.tesis.viewmodel.UiAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class NavItem(val icon: ImageVector, val selectedIcon: ImageVector, val label: String)

private const val TAB_SEARCH = 0
private const val TAB_DOWNLOADS = 2

private val navItems = listOf(
    NavItem(Icons.Outlined.Search, Icons.Filled.Search, "Buscar"),
    NavItem(Icons.Outlined.BookmarkBorder, Icons.Filled.Bookmark, "Guardadas"),
    NavItem(Icons.Outlined.FileDownload, Icons.Filled.FileDownload, "Descargas"),
    NavItem(Icons.Outlined.History, Icons.Filled.History, "Historial"),
    NavItem(Icons.Outlined.Settings, Icons.Filled.Settings, "Ajustes")
)

/** Tiempo para confirmar la salida con un segundo «atrás». */
private const val SALIDA_MS = 2_500L

@Composable
fun SjfApp(vm: AppViewModel, sentencias: SentenciasViewModel, claude: ClaudeViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_SEARCH) }
    var showBatchActions by remember { mutableStateOf(false) }
    var citationFor by remember { mutableStateOf<Tesis?>(null) }
    val selected by vm.selected.collectAsState()
    val searchState by vm.search.collectAsState()
    val batchState by vm.batchState.collectAsState()
    val settings by vm.settings.collectAsState()
    val lectura by vm.lectura.collectAsState()
    val verSentencias by sentencias.activa.collectAsState()
    val estadoSentencias by sentencias.estado.collectAsState()
    val edicionFiltros by sentencias.edicion.collectAsState()
    val detalleSentencia by sentencias.detalle.collectAsState()
    val documento by sentencias.documento.collectAsState()
    val pagina by sentencias.vista.collectAsState()
    val estadoClaude by claude.estado.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    // El estado de la lista vive aquí (y no dentro de la pestaña) para que
    // la posición de scroll se conserve al cambiar de pestaña.
    val resultsListState = rememberLazyListState()
    // Cada búsqueda nueva vuelve al inicio de la lista. El id atendido se
    // guarda para que girar la pantalla no repita el salto.
    var scrolledForSearch by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(searchState.searchId) {
        if (searchState.searchId != scrolledForSearch) {
            scrolledForSearch = searchState.searchId
            resultsListState.scrollToItem(0)
        }
    }

    val sentenciasListState = rememberLazyListState()
    var sentenciasDesplazadas by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(estadoSentencias.idBusqueda) {
        if (estadoSentencias.idBusqueda != sentenciasDesplazadas) {
            sentenciasDesplazadas = estadoSentencias.idBusqueda
            sentenciasListState.scrollToItem(0)
        }
    }

    fun selectTab(index: Int) {
        if (index != TAB_SEARCH && searchState.selectionMode) vm.exitSelection()
        tab = index
    }

    fun handleAction(action: UiAction) {
        when (action) {
            is UiAction.Undo -> action.run()
            is UiAction.OpenFile -> runCatching {
                context.startActivity(FileSharer.buildViewIntent(action.uri, action.mimeType))
            }.onFailure { vm.notify("No hay una app instalada para abrir este archivo") }
            UiAction.ShowDownloads -> {
                vm.closeDetail()
                sentencias.cerrarDetalle()
                showBatchActions = false
                selectTab(TAB_DOWNLOADS)
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.irABuscar.collect {
            sentencias.cerrarDetalle()
            sentencias.mostrar(false)
            selectTab(TAB_SEARCH)
        }
    }
    LaunchedEffect(Unit) { sentencias.abrirArchivo.collect(::handleAction) }

    LaunchedEffect(Unit) {
        merge(vm.messages, sentencias.mensajes, claude.mensajes).collect { msg ->
            // Un mensaje nuevo reemplaza al anterior en lugar de hacer cola.
            snackbarHostState.currentSnackbarData?.dismiss()
            launch {
                val result = snackbarHostState.showSnackbar(
                    message = msg.text,
                    actionLabel = msg.actionLabel,
                    duration = if (msg.action != null) SnackbarDuration.Long else SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) msg.action?.let(::handleAction)
            }
        }
    }

    // Atrás, de lo más particular a lo más general (las hojas y diálogos
    // abiertos manejan su propio «atrás» antes que todo esto):
    //  1. modo selección → lo cierra;
    //  2. otra pestaña → vuelve a «Buscar»;
    //  3. resultados de una búsqueda → vuelve a la pantalla de inicio (o a la
    //     lista de «Preguntar a Claude», si salieron de ella);
    //  4. inicio → pide confirmación; un segundo «atrás» sale de la app.
    val enResultados = tab == TAB_SEARCH && !searchState.selectionMode && (
        if (verSentencias) estadoSentencias.buscado || estadoSentencias.texto.isNotBlank() || estadoSentencias.consulta.cuantosFiltros > 0
        else searchState.searched || searchState.query.isNotBlank()
    )
    val enInicio = tab == TAB_SEARCH && !searchState.selectionMode && !enResultados
    var salidaPendiente by remember { mutableStateOf(false) }
    LaunchedEffect(salidaPendiente) {
        if (salidaPendiente) { delay(SALIDA_MS); salidaPendiente = false }
    }
    BackHandler(enabled = searchState.selectionMode) { vm.exitSelection() }
    BackHandler(enabled = !searchState.selectionMode && tab != TAB_SEARCH) { selectTab(TAB_SEARCH) }
    BackHandler(enabled = enResultados) {
        focusManager.clearFocus()
        when {
            estadoClaude.enResultados -> claude.abrir()
            verSentencias -> sentencias.volverAlInicio()
            else -> vm.volverAlInicio()
        }
    }
    LaunchedEffect(enResultados) { if (!enResultados) claude.olvidarOrigen() }
    // Con la salida pendiente este manejador se apaga y el «atrás» siguiente
    // llega al sistema, que cierra la app.
    BackHandler(enabled = enInicio && !salidaPendiente) {
        salidaPendiente = true
        vm.notify("Presiona atrás otra vez para salir")
    }

    // Los Snackbars se dibujan en la superficie más alta: una hoja modal
    // abierta taparía el host del Scaffold.
    val enElSitio = documento as? EstadoDocumento.EnElSitio
    val host = when {
        estadoClaude.visible -> "claude"
        detalleSentencia != null && enElSitio == null -> "sentencia"
        lectura != null -> "reader"
        showBatchActions -> "batch"
        selected != null -> "detail"
        else -> "app"
    }
    val snackbarSlot: @Composable () -> Unit = { AppSnackbarHost(snackbarHostState) }

    Box(Modifier.fillMaxSize()) {
        pagina?.let {
            SitioOficial(
                it, titulo = enElSitio?.titulo.orEmpty(), visible = enElSitio != null,
                onContexto = sentencias::usarContexto, onCerrar = sentencias::cancelarDocumento
            )
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { if (host == "app") snackbarSlot() },
            bottomBar = {
                Column {
                    // Barra de acciones por lote cuando hay selección activa.
                    AnimatedVisibility(
                        visible = tab == TAB_SEARCH && searchState.selectionMode && searchState.selected.isNotEmpty(),
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        BatchSelectionBar(
                            count = searchState.selected.size,
                            batchState = batchState,
                            onDownload = { vm.downloadBatch(vm.getSelectedTesis()) },
                            onMoreActions = { showBatchActions = true }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEachIndexed { index, item ->
                            val isSelected = tab == index
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    // La pestaña «Buscar» siempre lleva a la pantalla de inicio
                                    // (búsqueda nueva), venga de donde venga.
                                    if (index == TAB_SEARCH) {
                                        vm.exitSelection()
                                        if (verSentencias) sentencias.volverAlInicio() else vm.volverAlInicio()
                                        focusManager.clearFocus()
                                    }
                                    selectTab(index)
                                },
                                icon = {
                                    Icon(if (isSelected) item.selectedIcon else item.icon, contentDescription = null)
                                },
                                // Tamaño fijo: con el texto ampliado los nombres no caben en cinco pestañas.
                                label = { Text(item.label, fontSize = 12.sp, letterSpacing = 0.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> {
                        val selector: @Composable () -> Unit = {
                            SelectorFuente(verSentencias, Modifier.padding(start = Margen, end = Margen, top = 4.dp, bottom = 4.dp)) {
                                focusManager.clearFocus()
                                sentencias.mostrar(it)
                            }
                        }
                        val preguntar: @Composable () -> Unit = {
                            TarjetaClaude(estadoClaude) { focusManager.clearFocus(); claude.abrir() }
                        }
                        if (verSentencias) SentenciasScreen(sentencias, sentenciasListState, selector, preguntar)
                        else SearchScreen(vm, listState = resultsListState, selector = selector, preguntar = preguntar)
                    }
                    1 -> SavedScreen(vm, sentencias, onBrowse = { selectTab(TAB_SEARCH) })
                    2 -> DownloadsScreen(vm)
                    3 -> HistoryScreen(vm, onReRun = { query -> sentencias.mostrar(false); selectTab(TAB_SEARCH); vm.search(query) })
                    4 -> SettingsScreen(vm, debugContent = { DebugPanel(vm) })
                }
            }
        }
    }

    // Filtros y detalle de sentencias. Mientras la página oficial está al
    // frente el detalle se oculta, porque es una ventana aparte y la taparía.
    edicionFiltros?.let {
        FiltrosSentencias(
            it, onCambio = sentencias::editarFiltros, onReintentar = { sentencias.pedirOpciones() },
            onAplicar = sentencias::aplicarFiltros, onCerrar = sentencias::cerrarFiltros
        )
    }
    detalleSentencia?.takeIf { enElSitio == null }?.let {
        DetalleSentenciaScreen(sentencias, it, documento, snackbarHost = { if (host == "sentencia") snackbarSlot() })
    }

    // Hoja de detalle.
    selected?.let { tesis ->
        DetailSheet(
            vm = vm,
            tesis = tesis,
            onCitation = { citationFor = tesis },
            snackbarHost = { if (host == "detail") snackbarSlot() }
        )
    }

    // Lector de ejecutorias y votos, sobre la hoja de detalle.
    lectura?.let { l ->
        LectorDocumento(
            lectura = l,
            exportando = batchState is BatchState.Progress,
            onDismiss = vm::cerrarLectura,
            onDownload = vm::exportLectura,
            onRetry = vm::reintentarLectura,
            snackbarHost = { if (host == "reader") snackbarSlot() }
        )
    }

    // «Preguntar a Claude».
    if (estadoClaude.visible) ClaudeScreen(
        claude, estadoClaude, sentencias,
        onVer = { r ->
            val b = r.busqueda
            claude.verResultados()
            sentencias.mostrar(b.enSentencias)
            if (b.enSentencias) sentencias.buscar(b.consulta((r.hallazgos as? Carga.Listo)?.dato?.modo ?: b.modo))
            else vm.buscarCon(b.frase, b.materiaAplicada)
            selectTab(TAB_SEARCH)
        },
        snackbarHost = { if (host == "claude") snackbarSlot() }
    )

    // Diálogo de cita.
    citationFor?.let { pedida ->
        // Si el detalle terminó de cargar datos (clave, fuente…) después de
        // abrir el diálogo, la cita se arma con la versión más completa.
        val tesis = selected?.takeIf { it.registro == pedida.registro } ?: pedida
        CitationDialog(
            tesis = tesis,
            defaultStyle = settings.defaultCitationStyle,
            onDismiss = { citationFor = null }
        )
    }

    // Hoja de acciones por lote.
    if (showBatchActions) {
        BatchActionSheet(
            vm = vm,
            onDismiss = { showBatchActions = false },
            snackbarHost = { if (host == "batch") snackbarSlot() }
        )
    }
}

/** Snackbar con la paleta de la app: superficie inversa. */
@Composable
fun AppSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionColor = MaterialTheme.colorScheme.inversePrimary
        )
    }
}

/**
 * Barra de acciones por lote: descarga directa (primaria) y acceso a
 * más acciones (PDF combinado, ZIP, citas). Mientras corre la descarga
 * muestra el avance tesis por tesis en lugar de los botones.
 */
@Composable
private fun BatchSelectionBar(
    count: Int,
    batchState: BatchState,
    onDownload: () -> Unit,
    onMoreActions: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            when (val current = batchState) {
                is BatchState.Progress -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${current.stage}… ${current.current} de ${current.total}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                current.currentRubro,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (current.total == 0) 0f
                            else current.current.toFloat() / current.total.toFloat()
                        },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
                else -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "$count PDF",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "En Documents/SJF_Tesis",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        // Acción secundaria: más acciones (combinado, ZIP, citas).
                        FilledTonalIconButton(
                            onClick = onMoreActions,
                            shape = RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(Icons.Outlined.MoreHoriz, contentDescription = "Más acciones")
                        }
                        Spacer(Modifier.width(8.dp))
                        PrimaryButton(
                            text = "Descargar",
                            icon = Icons.Outlined.Download,
                            onClick = onDownload
                        )
                    }
                }
            }
        }
    }
}
