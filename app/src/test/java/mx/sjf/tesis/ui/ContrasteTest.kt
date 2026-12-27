package mx.sjf.tesis.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import mx.sjf.tesis.ui.theme.DarkColors
import mx.sjf.tesis.ui.theme.LightColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Todo texto de la app debe leerse bien en ambos temas (WCAG AA: 4.5 a 1). */
class ContrasteTest {

    private fun contraste(a: Color, b: Color): Float {
        val (claro, oscuro) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (claro + 0.05f) / (oscuro + 0.05f)
    }

    private fun revisar(tema: String, c: ColorScheme) {
        listOf(
            Triple("texto", c.onSurface, c.surface),
            Triple("texto sobre fondo", c.onBackground, c.background),
            Triple("texto sobre relleno", c.onSurface, c.surfaceVariant),
            Triple("secundario", c.onSurfaceVariant, c.surface),
            Triple("secundario sobre fondo", c.onSurfaceVariant, c.background),
            Triple("secundario sobre relleno", c.onSurfaceVariant, c.surfaceVariant),
            Triple("acción", c.primary, c.surface),
            Triple("botón", c.onPrimary, c.primary),
            Triple("seleccionado", c.onPrimaryContainer, c.primaryContainer),
            Triple("jurisprudencia", c.onTertiaryContainer, c.tertiaryContainer),
            Triple("error", c.error, c.surface),
            Triple("aviso", c.inverseOnSurface, c.inverseSurface),
            Triple("acción del aviso", c.inversePrimary, c.inverseSurface)
        ).forEach { (nombre, texto, fondo) ->
            val r = contraste(texto, fondo)
            assertTrue("$tema · $nombre: contraste $r", r >= 4.5f)
        }
    }

    @Test fun temaClaro() = revisar("claro", LightColors)
    @Test fun temaOscuro() = revisar("oscuro", DarkColors)
}
