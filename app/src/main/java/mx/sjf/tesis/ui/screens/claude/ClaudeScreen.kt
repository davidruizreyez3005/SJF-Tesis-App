package mx.sjf.tesis.ui.screens.claude

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import mx.sjf.tesis.data.model.BusquedaSugerida
import mx.sjf.tesis.data.model.ModoTexto
import mx.sjf.tesis.data.util.AbrirClaude
import mx.sjf.tesis.data.util.MensajesClaude
import mx.sjf.tesis.ui.components.FormaControl
import mx.sjf.tesis.ui.components.Margen
import mx.sjf.tesis.ui.components.OutlineButton
import mx.sjf.tesis.ui.components.PrimaryButton
import mx.sjf.tesis.ui.components.SectionLabel
import mx.sjf.tesis.ui.screens.search.esMx
import mx.sjf.tesis.viewmodel.Carga
import mx.sjf.tesis.viewmodel.ClaudeViewModel
import mx.sjf.tesis.viewmodel.EstadoClaude
import mx.sjf.tesis.viewmodel.RenglonClaude
import java.text.NumberFormat

/** Acceso desde la pantalla de inicio de «Buscar». */
@Composable
fun TarjetaClaude(estado: EstadoClaude, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val n = estado.busquedas.size
    Row(
        Modifier
            .padding(bottom = 12.dp).fillMaxWidth().clip(FormaControl).border(1.dp, c.outline, FormaControl)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.QuestionAnswer, null, tint = c.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (estado.asunto.vacio && n == 0) "Preguntar a Claude" else "Continuar con Claude",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                when {
                    n == 1 -> "1 búsqueda sugerida para tu asunto"
                    n > 1 -> "$n búsquedas sugeridas para tu asunto"
                    else -> "Describe tu asunto con tus palabras y te dice qué buscar"
                },
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * Ida y vuelta con Claude en una sola pantalla: describir el asunto, traer la
 * lista de búsquedas, hacerlas, y devolver los resultados. El botón de abajo
 * es siempre el paso que sigue.
 */
@Composable
fun ClaudeScreen(
    vm: ClaudeViewModel,
    estado: EstadoClaude,
    fuente: ClaudeViewModel.FuenteSentencias,
    onVer: (RenglonClaude) -> Unit,
    snackbarHost: @Composable () -> Unit
) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val hayLista = estado.busquedas.isNotEmpty()
    var editando by remember { mutableStateOf(false) }
    val verFormulario = !hayLista || editando

    // Estas funciones leen el estado: se pasan a los botones dentro de una
    // lambda. Como referencia (::preguntar), Compose no nota que cambió lo que
    // capturan y el botón seguiría usando el estado anterior.
    fun enviar(texto: String): Boolean = when (AbrirClaude.enviar(context, texto)) {
        AbrirClaude.Destino.APP -> true
        AbrirClaude.Destino.NAVEGADOR -> { vm.avisar("El texto está copiado. Pégalo en Claude."); true }
        AbrirClaude.Destino.NINGUNO -> { vm.avisar("No se pudo abrir Claude. El texto está copiado: pégalo ahí."); false }
    }
    fun preguntar() {
        if (estado.asunto.hechos.isBlank()) { vm.avisar("Describe primero qué pasó"); return }
        if (enviar(MensajesClaude.pregunta(estado.asunto))) editando = false
    }
    fun devolver() {
        val r = MensajesClaude.resultados(estado.asunto, estado.hechas)
        enviar(r.texto)
        if (r.incluidos < r.disponibles) vm.avisar("Se enviaron ${r.incluidos} de ${r.disponibles} resultados, los primeros de cada búsqueda")
    }

    Dialog(onDismissRequest = vm::cerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = c.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::cerrar) { Icon(Icons.Outlined.Close, "Cerrar") }
                    Text("Preguntar a Claude", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (!estado.asunto.vacio || hayLista) TextButton(onClick = { editando = false; vm.borrar() }) { Text("Borrar") }
                }
                HorizontalDivider(color = c.outlineVariant)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Margen, end = Margen, bottom = 24.dp)) {
                    if (verFormulario) Formulario(vm, estado) else ResumenAsunto(estado) { editando = true }
                    Respuesta(hayLista, onPegar = { vm.recibir(AbrirClaude.portapapeles(context)) })
                    if (hayLista) Lista(estado, onVer, vm::quitar)
                }
                // Con su propio espacio: encima del contenido taparía el botón de pegar.
                snackbarHost()
                HorizontalDivider(color = c.outlineVariant)
                val ancho = Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 12.dp)
                when {
                    verFormulario -> PrimaryButton("Abrir Claude", onClick = { preguntar() }, modifier = ancho, icon = Icons.AutoMirrored.Outlined.OpenInNew)
                    estado.buscando -> OutlineButton("Detener", onClick = vm::detener, modifier = ancho)
                    estado.pendientes == 0 && !estado.hayHallazgos ->
                        PrimaryButton("Pedir otras búsquedas", onClick = { devolver() }, modifier = ancho, icon = Icons.AutoMirrored.Outlined.OpenInNew)
                    estado.pendientes > 0 -> Column(ancho, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(
                            when {
                                estado.pendientes == estado.busquedas.size -> "Buscar todas"
                                estado.pendientes == 1 -> "Buscar la que falta"
                                else -> "Buscar las ${estado.pendientes} que faltan"
                            },
                            onClick = { vm.buscarTodas(fuente) }, modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.Search
                        )
                        if (estado.hayHallazgos) OutlineButton("Enviar lo encontrado a Claude", onClick = { devolver() }, modifier = Modifier.fillMaxWidth())
                    }
                    else -> PrimaryButton("Enviar resultados a Claude", onClick = { devolver() }, modifier = ancho, icon = Icons.AutoMirrored.Outlined.OpenInNew)
                }
            }
        }
    }
}

@Composable
private fun Nota(texto: String, modifier: Modifier = Modifier) =
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
private fun Formulario(vm: ClaudeViewModel, estado: EstadoClaude) {
    val a = estado.asunto
    SectionLabel("1. Describe tu asunto")
    Campo("¿Qué pasó?", a.hechos, lineas = 5, ejemplo = "El papá dejó de pagar la pensión y dice que no tiene trabajo") { vm.escribir(a.copy(hechos = it)) }
    Campo("¿Qué quieres lograr?", a.objetivo, lineas = 2, ejemplo = "Que vuelva a pagar y cubra lo que debe") { vm.escribir(a.copy(objetivo = it)) }
    Campo("Estado (opcional)", a.lugar, ejemplo = "Jalisco") { vm.escribir(a.copy(lugar = it)) }
    Campo("Etapa del asunto (opcional)", a.etapa, ejemplo = "Ya contestó la demanda") { vm.escribir(a.copy(etapa = it)) }
    Nota("No escribas nombres, domicilios ni CURP. Al tocar «Abrir Claude», este texto sale de la app hacia tu cuenta de Claude. Puedes escribir en español o en inglés.")
}

@Composable
private fun Campo(nombre: String, valor: String, lineas: Int = 1, ejemplo: String, onCambio: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Text(nombre, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
    OutlinedTextField(
        value = valor, onValueChange = onCambio,
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        placeholder = { Text("Ejemplo: $ejemplo", style = MaterialTheme.typography.bodyMedium) },
        minLines = lineas, singleLine = lineas == 1, shape = FormaControl,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.primary, unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = c.surfaceVariant, unfocusedContainerColor = c.surfaceVariant
        )
    )
}

@Composable
private fun ResumenAsunto(estado: EstadoClaude, onEditar: () -> Unit) {
    SectionLabel("1. Tu asunto")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            estado.asunto.hechos.ifBlank { "Sin describir. Agrégalo para que Claude pueda valorar los resultados." },
            style = MaterialTheme.typography.bodyMedium, maxLines = 3,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onEditar) { Text("Editar") }
    }
}

@Composable
private fun Respuesta(hayLista: Boolean, onPegar: () -> Unit) {
    val foco = LocalFocusManager.current
    SectionLabel("2. Trae la respuesta")
    Nota(
        if (hayLista) "Si Claude te da búsquedas nuevas, copia su respuesta y pégala para sumarlas."
        else "En Claude, envía el texto (si no aparece, pégalo: ya está copiado) y contesta sus preguntas. Cuando te dé la lista, copia la respuesta y vuelve aquí.",
        Modifier.padding(bottom = 12.dp)
    )
    OutlineButton("Pegar respuesta de Claude", onClick = { foco.clearFocus(); onPegar() }, modifier = Modifier.fillMaxWidth(), icon = Icons.Outlined.ContentPaste)
}

@Composable
private fun Lista(estado: EstadoClaude, onVer: (RenglonClaude) -> Unit, onQuitar: (BusquedaSugerida) -> Unit) {
    SectionLabel("3. Búsquedas")
    Nota("Toca una para ver sus resultados, o búscalas todas y envíaselas a Claude.", Modifier.padding(bottom = 4.dp))
    estado.busquedas.forEachIndexed { i, r ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        key(r.busqueda.clave) { Renglon(r, habilitado = !estado.buscando, { onVer(r) }, { onQuitar(r.busqueda) }) }
    }
}

@Composable
private fun Renglon(r: RenglonClaude, habilitado: Boolean, onVer: () -> Unit, onQuitar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val n = remember { NumberFormat.getIntegerInstance(esMx) }
    val b = r.busqueda
    Row(
        Modifier.fillMaxWidth().clickable(enabled = habilitado, onClick = onVer).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                listOfNotNull(if (b.enSentencias) "Sentencias" else "Tesis", b.materiaAplicada).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant
            )
            Text(b.frase, style = MaterialTheme.typography.titleMedium)
            if (b.motivo.isNotBlank()) Nota(b.motivo)
            when (val h = r.hallazgos) {
                null -> Unit
                Carga.Cargando -> Text("Buscando…", style = MaterialTheme.typography.labelMedium, color = c.primary)
                is Carga.Error -> Text(h.mensaje, style = MaterialTheme.typography.labelMedium, color = c.error)
                is Carga.Listo -> Text(
                    when (h.dato.total) { 0 -> "Sin resultados"; 1 -> "1 resultado"; else -> "${n.format(h.dato.total)} resultados" } +
                        if (h.dato.total > 0 && h.dato.modo != b.modo && h.dato.modo == ModoTexto.CERCANAS) " con las palabras cercanas" else "",
                    style = MaterialTheme.typography.labelMedium, color = if (h.dato.total > 0) c.primary else c.onSurfaceVariant
                )
            }
        }
        if (r.hallazgos is Carga.Cargando) CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.dp)
        else IconButton(onClick = onQuitar, enabled = habilitado) { Icon(Icons.Outlined.Close, "Quitar búsqueda", tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
    }
}
