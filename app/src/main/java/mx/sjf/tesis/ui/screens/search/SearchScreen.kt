package mx.sjf.tesis.ui.screens.search

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.ui.graphics.Color
import mx.sjf.tesis.ui.components.OutlineButton
import mx.sjf.tesis.ui.components.FormaChip
import mx.sjf.tesis.ui.components.FormaControl
import mx.sjf.tesis.ui.components.Margen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.data.model.HistoryEntry
import mx.sjf.tesis.ui.components.BrandMark
import mx.sjf.tesis.ui.components.EmptyState
import mx.sjf.tesis.ui.components.PrimaryButton
import mx.sjf.tesis.ui.components.PillChip
import mx.sjf.tesis.ui.components.PullToRefreshLayout
import mx.sjf.tesis.ui.components.ResultCard
import mx.sjf.tesis.ui.components.ResultSkeleton
import mx.sjf.tesis.ui.components.SectionLabel
import mx.sjf.tesis.ui.theme.WarnYellow
import mx.sjf.tesis.ui.theme.semanticColor
import mx.sjf.tesis.viewmodel.AppViewModel
import mx.sjf.tesis.viewmodel.MateriaFilter
import mx.sjf.tesis.viewmodel.SearchState
import mx.sjf.tesis.viewmodel.SortMode
import mx.sjf.tesis.viewmodel.TipoFilter
import java.text.NumberFormat
import java.util.Locale

private val suggestions = listOf(
    "extradición", "presunción de inocencia", "despido injustificado",
    "acceso a la información", "responsabilidad civil", "subordinación"
)

internal val esMx = Locale("es", "MX")

@Composable
fun SearchScreen(
    vm: AppViewModel,
    listState: LazyListState,
    /** Selector de fuente (tesis o sentencias), bajo el encabezado. */
    selector: @Composable () -> Unit = {},
    /** Acceso a «Preguntar a Claude», arriba de la pantalla de inicio. */
    preguntar: @Composable () -> Unit = {}
) {
    val state by vm.search.collectAsState()
    val saved by vm.saved.collectAsState()
    val history by vm.history.collectAsState()
    val settings by vm.settings.collectAsState()
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val savedRegistro = remember(saved) { saved.map { it.registro }.toSet() }

    Column(Modifier.fillMaxSize()) {
        Column {
            HeaderRow(
                selectionMode = state.selectionMode,
                selectedCount = state.selected.size,
                allSelected = state.results.isNotEmpty() && state.selected.size == state.results.size,
                canSelect = state.results.isNotEmpty(),
                onToggleSelection = vm::toggleSelectionMode,
                onSelectAll = vm::selectAllResults
            )
            if (!state.selectionMode) selector()
            SearchBarRow(
                query = state.query,
                onQueryChange = vm::updateQuery,
                onSearch = { focus.clearFocus(); vm.search() }
            )
            FilterRow(
                tipo = state.tipo,
                materia = state.materia,
                onTipo = vm::setTipo,
                onMateria = vm::setMateria
            )
            // Ayuda contextual del modo selección: solo visible al entrar.
            AnimatedVisibility(
                visible = state.selectionMode && state.selected.isEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Text(
                    "Toca las tesis que quieras incluir en la descarga",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(start = Margen, end = Margen, bottom = 10.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (state.searched && !state.loading) {
            ResultsHeader(state, onSort = vm::setSort, onRetry = vm::refresh)
        }
        val phase = when {
            state.loading -> "loading"
            !state.searched -> "idle"
            state.results.isEmpty() -> "empty"
            else -> "results"
        }
        // Pull-to-refresh sobre la zona de resultados: desliza hacia abajo para
        // volver a consultar la SCJN (invalida cachés) sin perder lo en pantalla.
        PullToRefreshLayout(
            isRefreshing = state.refreshing,
            enabled = state.searched && !state.loading,
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Crossfade(targetState = phase, label = "fases") { p ->
                when (p) {
                    "loading" -> Column { ResultSkeleton() }
                    "idle" -> SearchIdle(
                        recent = history.take(5),
                        preguntar = preguntar,
                        onSearch = { focus.clearFocus(); vm.search(it) }
                    )
                    "empty" -> if (!state.live && settings.apiDirect) EmptyState(
                        icon = Icons.Outlined.CloudOff,
                        title = "Sin conexión con la SCJN",
                        subtitle = "No fue posible consultar el Semanario Judicial y ninguna de tus tesis guardadas coincide con la búsqueda.",
                        actionLabel = "Reintentar",
                        onAction = vm::refresh
                    ) else EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "Sin resultados",
                        subtitle = if (state.query.isBlank()) {
                            "No hay tesis recientes con estos filtros.\nPrueba con otra materia o tipo de documento."
                        } else {
                            "No se encontraron tesis para «${state.query}».\nRevisa la ortografía, usa menos palabras o cambia los filtros."
                        }
                    )
                    else -> ResultsList(
                        state = state,
                        listState = listState,
                        savedRegistro = savedRegistro,
                        vm = vm,
                        haptics = haptics
                    )
                }
            }
        }
    }
}

/**
 * Lista de resultados con animación de colocación y long-press para seleccionar.
 *
 * Scroll infinito: al acercarse al final (a 4 tarjetas del borde) se solicita
 * automáticamente la siguiente página de 20 tesis — el usuario nunca toca
 * «Cargar más». El guard interno de loadMore() (loadingMore) evita disparos
 * duplicados, y si una carga falla el pie muestra «Reintentar» porque el
 * disparo automático no reintenta solo (sin bucles de errores).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultsList(
    state: SearchState,
    listState: LazyListState,
    savedRegistro: Set<Long>,
    vm: AppViewModel,
    haptics: HapticFeedback
) {
    // True cuando el último índice visible está a ≤4 tarjetas del final.
    // Solo depende de la geometría del scroll; los guards de estado
    // (canLoadMore) se evalúan dentro del efecto para evitar re-disparos.
    val nearBottom by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearBottom) {
        if (nearBottom && state.canLoadMore) vm.loadMore()
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(state.results, key = { it.registro }) { tesis ->
            Box(Modifier.animateItemPlacement()) {
                ResultCard(
                    tesis = tesis,
                    query = state.query,
                    isSaved = tesis.registro in savedRegistro,
                    onClick = {
                        if (state.selectionMode) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.toggleSelection(tesis.registro)
                        } else vm.openDetail(tesis)
                    },
                    onBookmark = { vm.toggleSaved(tesis) },
                    onLongClick = {
                        // Long-press: entrada estándar al modo selección múltiple.
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (state.selectionMode) vm.toggleSelection(tesis.registro)
                        else vm.beginSelection(tesis.registro)
                    },
                    selectionMode = state.selectionMode,
                    isSelected = tesis.registro in state.selected
                )
            }
        }
        if (state.canLoadMore) item(key = "load-more") {
            AutoLoadFooter(loading = state.loadingMore, onRetry = vm::loadMore)
        } else if (state.results.size >= 20) item(key = "end") {
            Text(
                "Fin de los resultados",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)
            )
        }
    }
}

@Composable
internal fun HeaderRow(
    selectionMode: Boolean = false,
    selectedCount: Int = 0,
    allSelected: Boolean = false,
    canSelect: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    detalle: String = "Semanario Judicial de la Federación"
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (selectionMode) 8.dp else Margen, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            // Encabezado contextual de selección: cerrar · contador · seleccionar todo.
            IconButton(onClick = onToggleSelection, modifier = Modifier.padding(end = 4.dp)) {
                Icon(Icons.Outlined.Close, "Salir de selección", tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                when (selectedCount) {
                    0 -> "Seleccionar tesis"
                    1 -> "1 seleccionada"
                    else -> "$selectedCount seleccionadas"
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onSelectAll) {
                Icon(
                    Icons.Outlined.SelectAll,
                    if (allSelected) "Quitar selección" else "Seleccionar todo",
                    tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            BrandMark(size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "SJF Tesis",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    detalle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canSelect) {
                IconButton(onClick = onToggleSelection) {
                    Icon(
                        Icons.Outlined.Checklist,
                        "Seleccionar varias tesis",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchBarRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    sugerencia: String = "Rubro, texto o registro"
) {
    // Campo + botón «Buscar» visible: no todos usan la tecla de búsqueda del
    // teclado. Con el campo vacío, buscar muestra las tesis más recientes.
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    sugerencia,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            shape = FormaControl,
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, "Borrar texto", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            )
        )
        Spacer(Modifier.width(10.dp))
        PrimaryButton(
            text = "Buscar",
            onClick = onSearch,
            // Misma altura que el campo (56dp) para que se lean como una sola pieza.
            modifier = Modifier.height(56.dp)
        )
    }
}

/** Filtros combinables: tipo de documento y materia, cada uno en su menú. */
@Composable
private fun FilterRow(
    tipo: TipoFilter,
    materia: MateriaFilter,
    onTipo: (TipoFilter) -> Unit,
    onMateria: (MateriaFilter) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Margen, end = Margen, top = 2.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DropdownChip(
            label = if (tipo == TipoFilter.TODOS) "Tipo" else tipo.label,
            active = tipo != TipoFilter.TODOS,
            options = TipoFilter.entries,
            current = tipo,
            optionLabel = { it.label },
            onSelect = onTipo
        )
        DropdownChip(
            label = if (materia == MateriaFilter.TODAS) "Materia" else materia.label,
            active = materia != MateriaFilter.TODAS,
            options = MateriaFilter.entries,
            current = materia,
            optionLabel = { it.label },
            onSelect = onMateria
        )
        if (tipo != TipoFilter.TODOS || materia != MateriaFilter.TODAS) {
            Text(
                "Limpiar",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (tipo != TipoFilter.TODOS) onTipo(TipoFilter.TODOS)
                        if (materia != MateriaFilter.TODAS) onMateria(MateriaFilter.TODAS)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
internal fun <T> DropdownChip(
    label: String,
    active: Boolean,
    options: List<T>,
    current: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val fg = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Box {
        Row(
            Modifier
                .clip(FormaChip)
                .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .border(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.outline,
                    FormaChip
                )
                .clickable { expanded = true }
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            )
            Icon(Icons.Outlined.ArrowDropDown, null, tint = fg, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = { onSelect(option); expanded = false },
                    trailingIcon = {
                        if (option == current) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                )
            }
        }
    }
}

@Composable
private fun ResultsHeader(state: SearchState, onSort: (SortMode) -> Unit, onRetry: () -> Unit) {
    val fmt = remember { NumberFormat.getIntegerInstance(esMx) }
    Row(
        Modifier.fillMaxWidth().padding(start = Margen, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(buildAnnotatedString {
            val total = maxOf(state.totalFromApi, state.results.size)
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) {
                append(fmt.format(total))
            }
            append(if (total == 1) " resultado" else " resultados")
        }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        SortMenu(current = state.sort, onSort = onSort)
    }
    if (!state.live) {
        OfflineBadge(
            retrying = state.refreshing, onClick = onRetry,
            modifier = Modifier.padding(start = Margen, end = Margen, bottom = 8.dp)
        )
    }
}

/** Aviso de que los resultados vienen de la base local; tocarlo reintenta. */
@Composable
private fun OfflineBadge(retrying: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = semanticColor(WarnYellow)
    Row(
        modifier
            .clip(FormaChip)
            .background(WarnYellow.copy(alpha = 0.14f))
            .clickable(enabled = !retrying, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (retrying) "Reconectando…" else "Sin conexión · Reintentar", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SortMenu(current: SortMode, onSort: (SortMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Outlined.Sort, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(current.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(mode.label) },
                    onClick = { onSort(mode); expanded = false },
                    trailingIcon = {
                        if (mode == current) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchIdle(recent: List<HistoryEntry>, preguntar: @Composable () -> Unit, onSearch: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Margen, vertical = 20.dp)
    ) {
        preguntar()
        Row(
            Modifier
                .fillMaxWidth()
                .clip(FormaControl)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable { onSearch("") }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Ver tesis más recientes",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Lo último publicado por la Suprema Corte y los tribunales federales",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward, null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp)
            )
        }
        if (recent.isNotEmpty()) {
            SectionLabel("Búsquedas recientes")
            Column(Modifier.fillMaxWidth()) {
                recent.forEachIndexed { i, entry ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSearch(entry.query) }
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            entry.query,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        SectionLabel("Temas frecuentes")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { s -> PillChip(s, active = false) { onSearch(s) } }
        }
    }
}

/**
 * Pie de scroll infinito: rueda «Cargando más tesis…» mientras llega la
 * siguiente página y reintento manual solo si la carga automática falló.
 */
@Composable
internal fun AutoLoadFooter(loading: Boolean, texto: String = "Cargando más tesis…", onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            OutlineButton("Reintentar", onClick = onRetry)
        }
    }
}
