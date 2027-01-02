package mx.sjf.tesis.ui.screens.sentencias

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex

/**
 * La página oficial desde la que se consultan las sentencias. Normalmente
 * queda detrás de la app, sin recibir toques ni foco. Solo pasa al frente
 * ([visible]) cuando hace falta que el usuario elija la sentencia en ella.
 */
@Composable
fun SitioOficial(pagina: WebView, titulo: String, visible: Boolean, onContexto: (android.content.Context?) -> Unit, onCerrar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().zIndex(if (visible) 1f else -1f)
            .then(if (visible) Modifier.statusBarsPadding().navigationBarsPadding().imePadding() else Modifier.clearAndSetSemantics {})
    ) {
        if (visible) {
            BackHandler(onBack = onCerrar)
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onCerrar) { Icon(Icons.Outlined.Close, "Cerrar") }
                        Column(Modifier.weight(1f).padding(end = 12.dp, top = 6.dp, bottom = 8.dp)) {
                            Text(titulo, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "En «Listado de Resoluciones», toca el ícono de descarga de la sentencia. La app la guardará.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                onContexto(ctx)
                pagina.apply { (parent as? ViewGroup)?.removeView(this) }
            },
            update = {
                it.isFocusable = visible
                it.isFocusableInTouchMode = visible
                it.importantForAccessibility =
                    if (visible) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            },
            onRelease = { onContexto(null) },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
}
