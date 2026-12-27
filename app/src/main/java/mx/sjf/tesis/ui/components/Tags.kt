package mx.sjf.tesis.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.data.model.Tesis

/**
 * Tipo de documento. Es el único dato con color propio: la jurisprudencia
 * obliga y la tesis aislada solo orienta, y eso debe verse de un vistazo.
 */
@Composable
fun TipoTag(tesis: Tesis, modifier: Modifier = Modifier) {
    if (tesis.tipo.isBlank()) return
    val c = MaterialTheme.colorScheme
    Text(
        text = when {
            tesis.esJurisprudencia -> "Jurisprudencia"
            tesis.tipo.contains("aislada", ignoreCase = true) -> "Tesis aislada"
            else -> tesis.tipo
        },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (tesis.esJurisprudencia) c.onTertiaryContainer else c.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (tesis.esJurisprudencia) c.tertiaryContainer else c.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** Instancia, época y materia en un renglón: «Pleno · Novena Época · Penal». */
fun metadatos(tesis: Tesis): String =
    listOf(tesis.instancia, tesis.epoca, tesis.materia).filter { it.isNotBlank() }.joinToString(" · ")

/** Título de sección dentro de una pantalla u hoja. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() }
    )
}
