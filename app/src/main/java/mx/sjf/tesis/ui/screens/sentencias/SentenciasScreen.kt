package mx.sjf.tesis.ui.screens.sentencias

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.OrdenSentencias
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.fechaSiseLarga
import mx.sjf.tesis.data.util.decodificarEntidades
import mx.sjf.tesis.data.util.textoPlano
import mx.sjf.tesis.ui.components.EmptyState
import mx.sjf.tesis.ui.components.FormaChip
import mx.sjf.tesis.ui.components.FormaControl
import mx.sjf.tesis.ui.components.Margen
import mx.sjf.tesis.ui.components.PillChip
import mx.sjf.tesis.ui.components.ResultSkeleton
import mx.sjf.tesis.ui.components.SectionLabel
import mx.sjf.tesis.ui.components.buildHighlighted
import mx.sjf.tesis.ui.screens.search.AutoLoadFooter
import mx.sjf.tesis.ui.screens.search.DropdownChip
import mx.sjf.tesis.ui.screens.search.HeaderRow
import mx.sjf.tesis.ui.screens.search.SearchBarRow
import mx.sjf.tesis.ui.screens.search.esMx
import mx.sjf.tesis.ui.theme.rubro
import mx.sjf.tesis.viewmodel.EstadoSentencias
import mx.sjf.tesis.viewmodel.SentenciasViewModel
import java.text.NumberFormat

private val ejemplos = listOf(
    "suspensión provisional", "pensión alimenticia", "prisión preventiva oficiosa",
    "despido injustificado", "interés superior del menor", "crédito fiscal"
)

/** Selector de dos opciones: «Tesis | Sentencias». */
@Composable
fun SelectorFuente(sentencias: Boolean, modifier: Modifier = Modifier, onCambio: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(FormaControl)
            .background(c.surfaceVariant)
            .padding(3.dp)
            .selectableGroup()
    ) {
        listOf("Tesis" to false, "Sentencias" to true).forEach { (nombre, valor) ->
            val elegida = sentencias == valor
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(FormaChip)
                    .background(if (elegida) c.surface else Color.Transparent)
                    .border(1.dp, if (elegida) c.outlineVariant else Color.Transparent, FormaChip)
                    .selectable(selected = elegida, role = Role.Tab) { onCambio(valor) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    nombre,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (elegida) c.onSurface else c.onSurfaceVariant,
                    fontWeight = if (elegida) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

/** Búsqueda en el Buscador de Sentencias (SISE) del Poder Judicial de la Federación. */
@Composable
fun SentenciasScreen(vm: SentenciasViewModel, listState: LazyListState, selector: @Composable () -> Unit, preguntar: @Composable () -> Unit = {}) {
    val estado by vm.estado.collectAsState()
    val guardadas by vm.guardadas.collectAsState()
    val recientes by vm.recientes.collectAsState()
    val total by vm.totalRegistradas.collectAsState()
    val foco = LocalFocusManager.current
    val ids = remember(guardadas) { guardadas.map { it.id }.toSet() }

    Column(Modifier.fillMaxSize()) {
        HeaderRow(detalle = "Sentencias del Poder Judicial de la Federación")
        selector()
        SearchBarRow(
            query = estado.texto,
            onQueryChange = vm::escribir,
            onSearch = { foco.clearFocus(); vm.buscar() },
            sugerencia = "Tema o expediente"
        )
        FilaDeFiltros(estado, vm)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (estado.buscado && !estado.cargando && estado.error == null && estado.resultados.isNotEmpty()) {
            Resumen(estado, vm::ordenar)
        }
        val fase = when {
            estado.cargando -> "cargando"
            estado.error != null -> "error"
            !estado.buscado -> "inicio"
            estado.resultados.isEmpty() -> "vacio"
            else -> "resultados"
        }
        Crossfade(targetState = fase, label = "fases") { f ->
            when (f) {
                "cargando" -> Column(Modifier.fillMaxSize()) {
                    Text(
                        if (total.isEmpty()) "Conectando con el buscador de sentencias. La primera vez puede tardar unos segundos…"
                        else "Buscando entre $total sentencias…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Margen, end = Margen, top = 14.dp)
                    )
                    ResultSkeleton()
                }
                "error" -> Desplazable { EmptyState(
                    icon = Icons.Outlined.CloudOff,
                    title = "No se pudo buscar",
                    subtitle = estado.error.orEmpty(),
                    actionLabel = "Reintentar",
                    onAction = vm::reintentar
                ) }
                "inicio" -> Inicio(total, recientes, preguntar, onBuscar = { foco.clearFocus(); vm.buscar(it) }, onFiltrar = { vm.abrirFiltros() })
                "vacio" -> Desplazable { SinResultados(estado, vm) }
                else -> Resultados(estado, listState, ids, vm)
            }
        }
    }
}

/** En pantallas bajas o con letra grande, el botón de un aviso puede quedar fuera de la vista. */
@Composable
private fun Desplazable(contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { contenido() }
}

@Composable
private fun SinResultados(estado: EstadoSentencias, vm: SentenciasViewModel) {
    val c = estado.consulta
    val variasPalabras = c.frase?.contains(' ') == true
    when {
        variasPalabras && c.modo == ModoTexto.FRASE -> EmptyState(
            icon = Icons.Outlined.SearchOff,
            title = "Sin resultados",
            subtitle = "Ninguna sentencia contiene la frase exacta «${c.texto}»" + (if (c.cuantosFiltros > 0) " con estos filtros." else "."),
            actionLabel = "Buscar las palabras cercanas",
            onAction = { vm.cambiarModo(ModoTexto.CERCANAS) }
        )
        c.cuantosFiltros > 0 && c.texto.isNotBlank() -> EmptyState(
            icon = Icons.Outlined.SearchOff,
            title = "Sin resultados",
            subtitle = "Ninguna sentencia coincide con «${c.texto}» y los filtros elegidos.",
            actionLabel = "Quitar filtros",
            onAction = vm::quitarFiltros
        )
        else -> EmptyState(
            icon = Icons.Outlined.SearchOff,
            title = "Sin resultados",
            subtitle = if (c.expediente != null) "No hay sentencias públicas del expediente ${c.expediente}."
                else "Revisa la ortografía, usa menos palabras o cambia los filtros."
        )
    }
}

@Composable
private fun FilaDeFiltros(estado: EstadoSentencias, vm: SentenciasViewModel) {
    val c = estado.consulta
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Margen, end = Margen, top = 2.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChipFiltro(
            if (c.cuantosFiltros == 0) "Filtros" else "Filtros · ${c.cuantosFiltros}",
            activo = c.cuantosFiltros > 0, conIcono = true
        ) { vm.abrirFiltros() }
        DropdownChip(
            label = c.modo.etiqueta,
            active = c.modo != ModoTexto.FRASE,
            options = ModoTexto.entries,
            current = c.modo,
            optionLabel = { it.etiqueta },
            onSelect = vm::cambiarModo
        )
        listOf(CampoSise.MATERIA, CampoSise.TIPO_ASUNTO, CampoSise.CIRCUITO).forEach { campo ->
            val v = c.filtros[campo].orEmpty()
            ChipFiltro(
                when (v.size) { 0 -> campo.titulo; 1 -> v.first(); else -> "${campo.titulo} · ${v.size}" },
                activo = v.isNotEmpty()
            ) { vm.abrirFiltros(campo) }
        }
        if (c.cuantosFiltros > 0) {
            Text(
                "Limpiar",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(FormaChip).clickable(onClick = vm::quitarFiltros).padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ChipFiltro(texto: String, activo: Boolean, conIcono: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val tinta = if (activo) c.onPrimaryContainer else c.onSurface
    Row(
        Modifier
            .clip(FormaChip)
            .background(if (activo) c.primaryContainer else Color.Transparent)
            .border(1.dp, if (activo) c.primaryContainer else c.outline, FormaChip)
            .clickable(onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (conIcono) {
            Icon(Icons.Outlined.Tune, null, tint = tinta, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            texto, style = MaterialTheme.typography.labelLarge, color = tinta, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp),
            fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun Resumen(estado: EstadoSentencias, onOrden: (OrdenSentencias) -> Unit) {
    val n = remember { NumberFormat.getIntegerInstance(esMx) }
    var abierto by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = Margen, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = c.onSurface, fontWeight = FontWeight.SemiBold)) { append(n.format(estado.total)) }
                append(if (estado.total == 1) " sentencia" else " sentencias")
            },
            style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.weight(1f)
        )
        Box {
            Row(
                Modifier.clip(FormaChip).clickable { abierto = true }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Outlined.Sort, "Ordenar", tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(estado.consulta.orden.etiqueta, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            }
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                OrdenSentencias.entries.forEach { o ->
                    DropdownMenuItem(
                        text = { Text(o.etiqueta) },
                        onClick = { abierto = false; onOrden(o) },
                        trailingIcon = { if (o == estado.consulta.orden) Icon(Icons.Outlined.Check, null, tint = c.primary) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Resultados(estado: EstadoSentencias, lista: LazyListState, guardadas: Set<String>, vm: SentenciasViewModel) {
    val cercaDelFinal by remember(lista) {
        derivedStateOf {
            val info = lista.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(cercaDelFinal, estado.pagina) { if (cercaDelFinal && estado.hayMas) vm.cargarMas() }

    LazyColumn(state = lista, contentPadding = PaddingValues(bottom = 24.dp)) {
        items(estado.resultados, key = { it.id }) { s ->
            TarjetaSentencia(
                s, consulta = estado.consulta.frase.orEmpty(), guardada = s.id in guardadas,
                onClick = { vm.abrir(s) }, onGuardar = { vm.alternarGuardada(s) }
            )
        }
        if (estado.hayMas) item(key = "mas") {
            AutoLoadFooter(loading = estado.cargandoMas, texto = "Cargando más sentencias…", onRetry = vm::cargarMas)
        } else if (estado.resultados.size >= 25) item(key = "fin") {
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

/** Trozo de texto del buscador, con lo que marcó entre `<em>` resaltado. */
fun marcado(fragmento: String, color: Color, fondo: Color): AnnotatedString = buildAnnotatedString {
    fun limpio(s: String) = decodificarEntidades(s.replace(Regex("<[^>]+>"), "")).replace(Regex("\\s+"), " ")
    var i = 0
    Regex("<em[^>]*>(.*?)</em>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(fragmento).forEach { m ->
        append(limpio(fragmento.substring(i, m.range.first)))
        withStyle(SpanStyle(color = color, background = fondo)) { append(limpio(m.groupValues[1])) }
        i = m.range.last + 1
    }
    append(limpio(fragmento.substring(i)))
}

/** Tipo de asunto, con la misma forma que el tipo de una tesis. */
@Composable
fun EtiquetaAsunto(texto: String, modifier: Modifier = Modifier) {
    if (texto.isBlank()) return
    val c = MaterialTheme.colorScheme
    Text(
        texto,
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(c.surfaceVariant).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun TarjetaSentencia(s: Sentencia, consulta: String, guardada: Boolean, onClick: () -> Unit, onGuardar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val color = c.onTertiaryContainer
    val fondo = c.tertiaryContainer
    val tema = remember(s.tema) { textoPlano(s.tema) }
    val sintesis = remember(s.sintesis) { textoPlano(s.sintesis) }
    val titulo = tema.ifBlank { sintesis }.ifBlank { "Sentencia sin tema registrado" }
    val previa = remember(s, consulta, color) {
        s.fragmentos.firstOrNull()?.let { marcado(it, color, fondo) }
            ?: buildHighlighted(if (tema.isBlank()) "" else sintesis, consulta, color, fondo)
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(start = Margen, end = Margen, top = 8.dp, bottom = 14.dp)) {
            Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    EtiquetaAsunto(s.tipoAsunto, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(10.dp))
                    Text(s.expediente, style = MaterialTheme.typography.labelLarge, color = c.onSurface, maxLines = 1)
                }
                IconButton(onClick = onGuardar, modifier = Modifier.size(44.dp).offset(x = 11.dp)) {
                    Icon(
                        if (guardada) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (guardada) "Quitar de Guardadas" else "Guardar",
                        tint = if (guardada) c.primary else c.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                buildHighlighted(titulo, consulta, color, fondo),
                style = MaterialTheme.typography.rubro, maxLines = 4, overflow = TextOverflow.Ellipsis
            )
            if (previa.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(previa, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            if (s.organo.isNotBlank()) {
                Text(s.organo, style = MaterialTheme.typography.labelMedium, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                listOf(fechaSiseLarga(s.fecha), s.materia).filter { it.isNotBlank() }.joinToString(" · ") +
                    if (s.conDocumento) "" else " · Sin documento",
                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(color = c.outlineVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Inicio(total: String, recientes: List<String>, preguntar: @Composable () -> Unit, onBuscar: (String) -> Unit, onFiltrar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Margen, vertical = 20.dp)) {
        preguntar()
        Row(
            Modifier.fillMaxWidth().clip(FormaControl).background(c.primaryContainer).clickable(onClick = onFiltrar).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Explorar por filtros", style = MaterialTheme.typography.titleMedium, color = c.onPrimaryContainer)
                Spacer(Modifier.height(2.dp))
                Text(
                    (if (total.isBlank()) "Sentencias" else "$total sentencias") +
                        " de juzgados y tribunales federales, por materia, órgano, lugar y fecha",
                    style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Outlined.Tune, null, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
        }
        if (recientes.isNotEmpty()) {
            SectionLabel("Búsquedas recientes")
            recientes.take(5).forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = c.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().clickable { onBuscar(r) }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.History, null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(r, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        SectionLabel("Temas frecuentes")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) { ejemplos.forEach { e -> PillChip(e, active = false) { onBuscar(e) } } }
        SectionLabel("Cómo buscar")
        listOf(
            "Un tema busca en el tema y el contenido de cada sentencia.",
            "Un número como 123/2024 busca ese expediente. Agrega el órgano o el tipo de asunto para distinguirlo.",
            "Las sentencias son versiones públicas: orientan un argumento, pero no obligan como la jurisprudencia."
        ).forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}
