package mx.sjf.tesis.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.data.model.Tesis
import mx.sjf.tesis.data.util.formatDateLong
import mx.sjf.tesis.data.util.textoPlano
import mx.sjf.tesis.ui.theme.rubro

/**
 * Tesis en una lista: tipo y clave, rubro, inicio del texto, y al pie de dónde
 * viene (instancia, época, materia, registro y fecha). Ocupa todo el ancho y
 * se separa de la siguiente con una línea, como un índice impreso.
 *
 * Mantener presionado entra al modo selección.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ResultCard(
    tesis: Tesis,
    query: String,
    isSaved: Boolean,
    onClick: () -> Unit,
    onBookmark: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val previa = remember(tesis.texto) { textoPlano(tesis.texto) }
    val c = MaterialTheme.colorScheme
    val fondo by animateColorAsState(
        if (isSelected) c.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
        tween(180), label = "fondo"
    )
    Column(
        modifier
            .fillMaxWidth()
            .background(fondo)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(Modifier.padding(start = Margen, end = Margen, top = 8.dp, bottom = 14.dp)) {
            Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                TipoTag(tesis)
                if (tesis.tipo.isNotBlank()) Spacer(Modifier.width(10.dp))
                Text(
                    tesis.clave,
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectionMode) {
                    CheckToggle(checked = isSelected)
                } else {
                    // offset: alinea el ícono con el margen sin perder área táctil.
                    IconButton(onClick = onBookmark, modifier = Modifier.size(44.dp).offset(x = 11.dp)) {
                        Icon(
                            if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Quitar de Guardadas" else "Guardar",
                            tint = if (isSaved) c.primary else c.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            HighlightedText(
                text = tesis.rubro.ifBlank { "Tesis sin rubro" },
                query = query,
                style = MaterialTheme.typography.rubro,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (previa.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    previa,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            val origen = metadatos(tesis)
            if (origen.isNotBlank()) {
                Text(origen, style = MaterialTheme.typography.labelMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                listOf("Registro ${tesis.registro}", formatDateLong(tesis.fecha)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(color = c.outlineVariant)
    }
}
