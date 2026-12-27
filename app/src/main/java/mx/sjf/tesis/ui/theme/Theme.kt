package mx.sjf.tesis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val LocalIsDark = staticCompositionLocalOf { true }

val DarkColors = darkColorScheme(
    primary = Cielo,
    onPrimary = TintaOscura,
    primaryContainer = CieloSuave,
    onPrimaryContainer = CieloClaro,
    secondary = Cielo,
    onSecondary = TintaOscura,
    secondaryContainer = CieloSuave,
    onSecondaryContainer = CieloClaro,
    tertiary = DoradoOscuro,
    onTertiary = Color(0xFF2B2108),
    tertiaryContainer = DoradoSuaveOscuro,
    onTertiaryContainer = Color(0xFFF0D89F),
    background = FondoOscuro,
    onBackground = TextoOscuro,
    surface = PapelOscuro,
    onSurface = TextoOscuro,
    surfaceVariant = RellenoOscuro,
    onSurfaceVariant = TextoSecundarioOscuro,
    surfaceTint = PapelOscuro,
    surfaceContainerLowest = FondoOscuro,
    surfaceContainerLow = PapelOscuro,
    surfaceContainer = RellenoOscuro,
    surfaceContainerHigh = RellenoOscuro,
    surfaceContainerHighest = RellenoOscuro,
    inverseSurface = TextoOscuro,
    inverseOnSurface = TextoClaro,
    inversePrimary = Tinta,
    outline = LineaOscura,
    outlineVariant = LineaSutilOscura,
    error = ErrorRed,
    onError = Color(0xFF3B0A0A)
)

val LightColors = lightColorScheme(
    primary = Tinta,
    onPrimary = Color.White,
    primaryContainer = TintaSuave,
    onPrimaryContainer = TintaOscura,
    secondary = Tinta,
    onSecondary = Color.White,
    secondaryContainer = TintaSuave,
    onSecondaryContainer = TintaOscura,
    tertiary = DoradoClaro,
    onTertiary = Color.White,
    tertiaryContainer = DoradoSuaveClaro,
    onTertiaryContainer = Color(0xFF5A3F08),
    background = PapelClaro,
    onBackground = TextoClaro,
    surface = PapelClaro,
    onSurface = TextoClaro,
    surfaceVariant = RellenoClaro,
    onSurfaceVariant = TextoSecundarioClaro,
    surfaceTint = PapelClaro,
    surfaceContainerLowest = PapelClaro,
    surfaceContainerLow = PapelClaro,
    surfaceContainer = PapelClaro,
    surfaceContainerHigh = PapelClaro,
    surfaceContainerHighest = RellenoClaro,
    inverseSurface = Color(0xFF26313E),
    inverseOnSurface = Color(0xFFF1F4F8),
    inversePrimary = Cielo,
    outline = LineaClara,
    outlineVariant = LineaSutilClara,
    error = Color(0xFFB3261E),
    onError = Color.White
)

/** Tema de la app con manejo explícito de modo claro/oscuro y escala de fuente. */
@Composable
fun SjfTheme(
    darkTheme: Boolean = true,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalIsDark provides darkTheme) {
        MaterialTheme(
            colorScheme = colors,
            typography = appTypography(fontScale),
            content = content
        )
    }
}

@Composable
fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun semanticColor(c: Color): Color = if (isDark()) c else androidx.compose.ui.graphics.lerp(c, Color.Black, 0.45f)
