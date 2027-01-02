package mx.sjf.tesis.ui.screens.sentencias

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import mx.sjf.tesis.data.model.CampoSise
import mx.sjf.tesis.data.model.ConsultaSentencias
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.model.OpcionSise
import mx.sjf.tesis.data.model.larga
import mx.sjf.tesis.data.util.foldAccents
import mx.sjf.tesis.ui.components.CheckToggle
import mx.sjf.tesis.ui.components.EmptyState
import mx.sjf.tesis.ui.components.FormaControl
import mx.sjf.tesis.ui.components.Margen
import mx.sjf.tesis.ui.components.PillChip
import mx.sjf.tesis.ui.components.PrimaryButton
import mx.sjf.tesis.ui.components.SectionLabel
import mx.sjf.tesis.ui.screens.search.esMx
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.EdicionFiltros
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Filtros de sentencias a pantalla completa. Cada filtro abre su lista de
 * opciones, con cuántas sentencias quedan en cada una según lo ya elegido.
 */
@Composable
fun FiltrosSentencias(
    edicion: EdicionFiltros,
    onCambio: (ConsultaSentencias) -> Unit,
    onReintentar: () -> Unit,
    onAplicar: () -> Unit,
    onCerrar: () -> Unit
) {
    var campo by remember { mutableStateOf(edicion.campo) }
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                val c = edicion.consulta
                // Si se abrió en un filtro concreto, «atrás» cierra; si no, vuelve a la lista.
                val volver = { if (edicion.campo != null) onCerrar() else campo = null }
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (campo == null) IconButton(onClick = onCerrar) { Icon(Icons.Outlined.Close, "Cerrar") }
                    else IconButton(onClick = volver) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
                    Text(
                        campo?.titulo ?: "Filtros", style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    val hay = campo?.let { c.filtros[it].orEmpty().isNotEmpty() } ?: (c.cuantosFiltros > 0)
                    if (hay) TextButton(onClick = { onCambio(campo?.let { c.con(it, emptySet()) } ?: c.sinFiltros()) }) { Text("Limpiar") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f)) {
                    val actual = campo
                    if (actual == null) ListaDeFiltros(c, onCambio) { campo = it }
                    else {
                        BackHandler(onBack = volver)
                        Opciones(actual, edicion, onReintentar) { onCambio(c.con(actual, it)) }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PrimaryButton(
                    "Ver sentencias", onClick = onAplicar,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListaDeFiltros(c: ConsultaSentencias, onCambio: (ConsultaSentencias) -> Unit, onAbrir: (CampoSise) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Margen)) {
        SectionLabel("Asunto")
        listOf(CampoSise.MATERIA, CampoSise.TIPO_ASUNTO).forEach { Renglon(it, c, onAbrir) }
        SectionLabel("Órgano y lugar")
        listOf(CampoSise.CIRCUITO, CampoSise.ESTADO, CampoSise.CIUDAD, CampoSise.TIPO_ORGANO, CampoSise.ESPECIALIDAD, CampoSise.ORGANO)
            .forEach { Renglon(it, c, onAbrir) }
        SectionLabel("Fecha de la sentencia")
        Fechas(c, onCambio)
        SectionLabel("Cómo buscar el texto")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ModoTexto.entries.forEach { m -> PillChip(m.etiqueta, active = m == c.modo) { onCambio(c.copy(modo = m)) } }
        }
        Text(
            c.modo.explicacion + ".",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
        if (c.modo == ModoTexto.CERCANAS) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(5, 10, 25, 50).forEach { n -> PillChip("$n", active = n == c.distancia) { onCambio(c.copy(distancia = n)) } }
                Text("palabras", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Renglon(campo: CampoSise, c: ConsultaSentencias, onAbrir: (CampoSise) -> Unit) {
    val v = c.filtros[campo].orEmpty()
    Row(
        Modifier.fillMaxWidth().clickable { onAbrir(campo) }.heightIn(min = 52.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(campo.titulo, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (v.isEmpty()) campo.cualquiera else v.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = if (v.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

private enum class Extremo { DESDE, HASTA }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun Fechas(c: ConsultaSentencias, onCambio: (ConsultaSentencias) -> Unit) {
    val hoy = remember { LocalDate.now() }
    var eligiendo by remember { mutableStateOf<Extremo?>(null) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PillChip("Cualquiera", active = c.desde == null && c.hasta == null) { onCambio(c.copy(desde = null, hasta = null)) }
        listOf(1 to "Último año", 3 to "Últimos 3 años", 5 to "Últimos 5 años").forEach { (n, nombre) ->
            val d = hoy.minusYears(n.toLong())
            PillChip(nombre, active = c.desde == d && c.hasta == null) { onCambio(c.copy(desde = d, hasta = null)) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CajaFecha("Desde", c.desde, Modifier.weight(1f)) { eligiendo = Extremo.DESDE }
        CajaFecha("Hasta", c.hasta, Modifier.weight(1f)) { eligiendo = Extremo.HASTA }
    }
    eligiendo?.let { extremo ->
        val inicial = (if (extremo == Extremo.DESDE) c.desde else c.hasta) ?: hoy
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = inicial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1990..hoy.year
        )
        DatePickerDialog(
            onDismissRequest = { eligiendo = null },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        // Un rango al revés no tiene sentido: el otro extremo se suelta.
                        onCambio(
                            if (extremo == Extremo.DESDE) c.copy(desde = d, hasta = c.hasta?.takeIf { it >= d })
                            else c.copy(hasta = d, desde = c.desde?.takeIf { it <= d })
                        )
                    }
                    eligiendo = null
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { eligiendo = null }) { Text("Cancelar") } }
        ) { DatePicker(estado, title = null) }
    }
}

@Composable
private fun CajaFecha(nombre: String, fecha: LocalDate?, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = FormaControl, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(nombre, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(fecha?.larga() ?: "Sin límite", style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        }
    }
}

@Composable
private fun Opciones(campo: CampoSise, edicion: EdicionFiltros, onReintentar: () -> Unit, onCambio: (Set<String>) -> Unit) {
    val elegidas = edicion.consulta.filtros[campo].orEmpty()
    when (val o = edicion.opciones) {
        Carga.Cargando -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text("Cargando opciones…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is Carga.Error -> EmptyState(Icons.Outlined.CloudOff, "No se cargaron las opciones", o.mensaje, actionLabel = "Reintentar", onAction = onReintentar)
        is Carga.Listo -> {
            var filtro by remember(campo) { mutableStateOf("") }
            val n = remember { NumberFormat.getIntegerInstance(esMx) }
            val todas = o.dato[campo].orEmpty()
            val visibles = remember(todas, filtro, elegidas) {
                val palabras = filtro.trim().lowercase().foldAccents().split(' ').filter { it.isNotEmpty() }
                // Lo elegido se conserva arriba aunque ya no tenga sentencias.
                val faltantes = elegidas.filter { e -> todas.none { it.valor == e } }.map { OpcionSise(it, 0) }
                (faltantes + todas).filter { op ->
                    val v = op.valor.lowercase().foldAccents()
                    palabras.all { it in v }
                }.sortedByDescending { it.valor in elegidas }
            }
            Column {
                if (todas.size > 12) OutlinedTextField(
                    value = filtro, onValueChange = { filtro = it }, singleLine = true, shape = FormaControl,
                    placeholder = { Text("Filtrar opciones", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 10.dp)
                )
                if (visibles.isEmpty()) Text(
                    "No hay opciones con la selección actual.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Margen)
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visibles, key = { it.valor }) { op ->
                        val si = op.valor in elegidas
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(si, role = Role.Checkbox) { onCambio(if (it) elegidas + op.valor else elegidas - op.valor) }
                                .heightIn(min = 52.dp).padding(horizontal = Margen, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CheckToggle(si)
                            Spacer(Modifier.width(14.dp))
                            Text(op.valor, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            Text(n.format(op.cuantas), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 58.dp))
                    }
                }
            }
        }
    }
}
