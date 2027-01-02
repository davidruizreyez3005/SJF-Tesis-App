package mx.sjf.tesis.ui.screens.sentencias

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import mx.sjf.tesis.data.model.Acuerdo
import mx.sjf.tesis.data.model.Resolucion
import mx.sjf.tesis.data.model.Sentencia
import mx.sjf.tesis.data.model.fechaSiseLarga
import mx.sjf.tesis.data.util.CitaSentencia
import mx.sjf.tesis.data.util.EstiloCitaSentencia
import mx.sjf.tesis.data.util.parrafosPlanos
import mx.sjf.tesis.data.util.textoPlano
import mx.sjf.tesis.ui.components.FooterButton
import mx.sjf.tesis.ui.components.FormaControl
import mx.sjf.tesis.ui.components.InfoRow
import mx.sjf.tesis.ui.components.Margen
import mx.sjf.tesis.ui.components.OutlineButton
import mx.sjf.tesis.ui.components.PillChip
import mx.sjf.tesis.ui.components.PrimaryButton
import mx.sjf.tesis.ui.components.SectionLabel
import mx.sjf.tesis.ui.components.buildHighlighted
import mx.sjf.tesis.ui.theme.lectura
import mx.sjf.tesis.ui.theme.rubro
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.DetalleSentencia
import mx.sjf.tesis.viewmodel.EstadoDocumento
import mx.sjf.tesis.viewmodel.SentenciasViewModel

/** Una sentencia con su expediente: síntesis, resoluciones, datos y acuerdos. */
@Composable
fun DetalleSentenciaScreen(
    vm: SentenciasViewModel,
    detalle: DetalleSentencia,
    documento: EstadoDocumento,
    snackbarHost: @Composable () -> Unit
) {
    val s = detalle.sentencia
    val context = LocalContext.current
    val guardadas by vm.guardadas.collectAsState()
    val consulta = vm.estado.collectAsState().value.consulta.frase.orEmpty()
    val guardada = guardadas.any { it.id == s.id }
    val ocupado = documento != EstadoDocumento.Ninguno
    var citando by remember { mutableStateOf(false) }

    fun abrirSitio() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }
            .onFailure { vm.avisar("No se encontró un navegador para abrir el enlace") }
    }

    Dialog(onDismissRequest = vm::cerrarDetalle, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::cerrarDetalle) { Icon(Icons.Outlined.Close, "Cerrar") }
                    Column(Modifier.weight(1f)) {
                        Text(
                            s.titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text("NEUN ${s.neun}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { abrirSitio() }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Ver en el sitio oficial") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f)) {
                    Contenido(vm, detalle, consulta, ocupado)
                    Box(Modifier.align(Alignment.BottomCenter)) { snackbarHost() }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (ocupado) Avance(documento, vm::cancelarDocumento)
                else Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FooterButton(
                        if (guardada) "Guardada" else "Guardar",
                        if (guardada) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, modifier = Modifier.weight(1f)
                    ) { vm.alternarGuardada(s) }
                    FooterButton("Compartir", Icons.Outlined.Share, modifier = Modifier.weight(1f)) {
                        compartir(context, s.titulo, CitaSentencia.construir(s, EstiloCitaSentencia.FICHA))
                    }
                    FooterButton("Citar", Icons.Outlined.FormatQuote, modifier = Modifier.weight(1f)) { citando = true }
                    FooterButton("Sentencia", Icons.Outlined.PictureAsPdf, primary = true, modifier = Modifier.weight(1f)) { vm.obtenerSentencia(s) }
                }
            }
        }
    }
    if (citando) CitaDeSentencia(s) { citando = false }
}

private fun compartir(context: Context, asunto: String, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, asunto)
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    runCatching { context.startActivity(Intent.createChooser(envio, "Compartir")) }
}

@Composable
private fun Avance(documento: EstadoDocumento, onCancelar: () -> Unit) {
    Column {
        LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), trackColor = MaterialTheme.colorScheme.surfaceVariant)
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = Margen, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (documento is EstadoDocumento.Descargando) "Guardando la sentencia…" else "Pidiendo la versión pública…",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    "El sitio oficial puede tardar unos segundos",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        }
    }
}

@Composable
private fun Contenido(vm: SentenciasViewModel, d: DetalleSentencia, consulta: String, ocupado: Boolean) {
    val s = d.sentencia
    val c = MaterialTheme.colorScheme
    val acuerdos = (d.acuerdos as? Carga.Listo)?.dato.orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Margen, end = Margen, top = 16.dp, bottom = 24.dp)) {
        item(key = "cabezal") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EtiquetaAsunto(s.tipoAsunto, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(10.dp))
                    SelectionContainer { Text(s.expediente, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                }
                val tema = remember(s.tema) { textoPlano(s.tema) }
                if (tema.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    SelectionContainer {
                        Text(buildHighlighted(tema, consulta, c.onTertiaryContainer, c.tertiaryContainer), style = MaterialTheme.typography.rubro)
                    }
                }
                Spacer(Modifier.height(12.dp))
                listOf(
                    s.organo, listOf(fechaSiseLarga(s.fecha), s.materia).filter { it.isNotBlank() }.joinToString(" · ")
                ).filter { it.isNotBlank() }.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
        }
        item(key = "sintesis") {
            Column {
                SectionLabel("Síntesis")
                when (val t = d.sintesis) {
                    Carga.Cargando -> if (s.sintesis.isBlank()) Cargando("Obteniendo la síntesis…") else Sintesis(s.sintesis, consulta)
                    is Carga.Error -> Nota(t.mensaje, "Reintentar") { vm.abrir(s) }
                    is Carga.Listo -> if (t.dato.isBlank()) Nota("El órgano no publicó una síntesis. Consulta la versión pública de la sentencia.")
                        else Sintesis(t.dato, consulta)
                }
            }
        }
        if (s.fragmentos.isNotEmpty()) item(key = "fragmentos") {
            Column {
                SectionLabel("Coincidencias con tu búsqueda")
                s.fragmentos.take(6).forEach { f ->
                    SelectionContainer {
                        Text(
                            marcado("… ${f.trim()} …", c.onTertiaryContainer, c.tertiaryContainer),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(FormaControl).background(c.surfaceVariant).padding(12.dp)
                        )
                    }
                }
            }
        }
        item(key = "resoluciones") {
            Column {
                SectionLabel("Resoluciones del expediente")
                when (val r = d.resoluciones) {
                    Carga.Cargando -> Cargando("Obteniendo las resoluciones…")
                    is Carga.Error -> Nota(r.mensaje, "Reintentar") { vm.abrir(s) }
                    is Carga.Listo -> if (r.dato.isEmpty()) Nota("El expediente no tiene otras resoluciones publicadas.")
                        else r.dato.forEachIndexed { i, x ->
                            if (i > 0) HorizontalDivider(color = c.outlineVariant)
                            RenglonResolucion(x, actual = x.sintesisOrden == s.sintesisOrden && x.numeroOrden == s.numeroOrden, habilitado = !ocupado) {
                                vm.obtenerSentencia(
                                    s.copy(
                                        sintesisOrden = x.sintesisOrden, numeroOrden = x.numeroOrden, fecha = x.fecha,
                                        tema = x.tema, sintesis = "", fragmentos = emptyList()
                                    )
                                )
                            }
                        }
                }
            }
        }
        item(key = "datos") {
            Column {
                SectionLabel("Datos del asunto")
                InfoRow("Expediente", s.expediente)
                InfoRow("NEUN", s.neun.toString())
                InfoRow("Órgano", s.organo)
                InfoRow("Titular", s.titular)
                InfoRow("Circuito", s.circuito)
                InfoRow("Especialidad", s.especialidad)
                InfoRow("Materia", s.materia)
                when (val r = d.registro) {
                    Carga.Cargando -> Cargando("Obteniendo los datos de captura…")
                    is Carga.Error -> Nota(r.mensaje)
                    is Carga.Listo -> r.dato.forEach { sec ->
                        if (sec.titulo.isNotBlank()) Text(
                            sec.titulo, style = MaterialTheme.typography.labelLarge, color = c.primary,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                        )
                        sec.datos.forEach { (etiqueta, valor) -> InfoRow(etiqueta, textoPlano(valor)) }
                    }
                }
            }
        }
        item(key = "acuerdos") {
            Column {
                SectionLabel("Acuerdos publicados")
                when (val a = d.acuerdos) {
                    null -> OutlineButton("Ver acuerdos", onClick = vm::cargarAcuerdos, modifier = Modifier.fillMaxWidth())
                    Carga.Cargando -> Cargando("Obteniendo los acuerdos…")
                    is Carga.Error -> Nota(a.mensaje, "Reintentar", vm::cargarAcuerdos)
                    is Carga.Listo -> if (a.dato.isEmpty()) Nota("No hay acuerdos publicados.")
                }
            }
        }
        itemsIndexed(acuerdos) { i, a ->
            if (i > 0) HorizontalDivider(color = c.outlineVariant)
            RenglonAcuerdo(a) { vm.completarAcuerdo(a) }
        }
        if (acuerdos.isNotEmpty() && d.paginaAcuerdos < d.paginasAcuerdos) item(key = "mas-acuerdos") {
            if (d.cargandoMasAcuerdos) Cargando("Cargando más acuerdos…")
            else OutlineButton("Más acuerdos", onClick = vm::cargarAcuerdos, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

@Composable
private fun Sintesis(texto: String, consulta: String) {
    val c = MaterialTheme.colorScheme
    val parrafos = remember(texto) { parrafosPlanos(texto) }
    SelectionContainer {
        Column {
            parrafos.forEach {
                Text(
                    buildHighlighted(it, consulta, c.onTertiaryContainer, c.tertiaryContainer),
                    style = MaterialTheme.typography.lectura, modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun RenglonResolucion(r: Resolucion, actual: Boolean, habilitado: Boolean, onDescargar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                fechaSiseLarga(r.fecha) + if (actual) " · Esta sentencia" else "",
                style = MaterialTheme.typography.labelLarge, color = if (actual) c.primary else c.onSurface
            )
            val tema = remember(r.tema) { textoPlano(r.tema) }
            if (tema.isNotBlank()) Text(tema, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (r.conDocumento) IconButton(onClick = onDescargar, enabled = habilitado) { Icon(Icons.Outlined.Download, "Descargar esta resolución") }
    }
}

@Composable
private fun RenglonAcuerdo(a: Acuerdo, onCompletar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            listOf(fechaSiseLarga(a.fecha), a.cuaderno).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(Modifier.height(4.dp))
        SelectionContainer { Text(textoPlano(a.resumen), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
        if (a.recortado) Text(
            "Ver completo", style = MaterialTheme.typography.labelLarge, color = c.primary,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCompletar).padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun Cargando(texto: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Nota(texto: String, accion: String? = null, onAccion: () -> Unit = {}) {
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (accion != null) OutlineButton(accion, onClick = onAccion, modifier = Modifier.padding(top = 10.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitaDeSentencia(s: Sentencia, onCerrar: () -> Unit) {
    val context = LocalContext.current
    var estilo by remember { mutableStateOf(EstiloCitaSentencia.ESCRITO) }
    val cita = remember(s, estilo) { CitaSentencia.construir(s, estilo) }
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Margen).navigationBarsPadding()) {
            Text("Citar la sentencia", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EstiloCitaSentencia.entries.forEach { e -> PillChip(e.etiqueta, active = e == estilo) { estilo = e } }
            }
            Spacer(Modifier.height(8.dp))
            Text(estilo.descripcion + ".", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            SelectionContainer {
                Text(
                    cita, style = MaterialTheme.typography.lectura,
                    modifier = Modifier.fillMaxWidth().clip(FormaControl).background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(16.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Copiar", icon = Icons.Outlined.ContentCopy, modifier = Modifier.weight(1f), onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Cita", cita))
                    // Android 13+ ya muestra su propia confirmación al copiar.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Cita copiada", Toast.LENGTH_SHORT).show()
                })
                OutlineButton("Compartir", icon = Icons.Outlined.Share, modifier = Modifier.weight(1f), onClick = { compartir(context, s.titulo, cita) })
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
