package mx.sjf.tesis.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import mx.sjf.tesis.R

/** Source Serif 4 para títulos de pantalla y la marca (dibujo para tamaños grandes). */
val TituloSerif = FontFamily(Font(R.font.source_serif_title_600, FontWeight.SemiBold))

/**
 * Source Serif 4 para el contenido jurídico: rubros, tesis y sentencias. Los
 * controles y metadatos usan la sans del sistema, así se distingue de un
 * vistazo lo que dice el documento de lo que dice la app.
 */
val TextoSerif = FontFamily(
    Font(R.font.source_serif_text_400, FontWeight.Normal),
    Font(R.font.source_serif_text_600, FontWeight.SemiBold)
)

/**
 * Texto corrido en español: división silábica y cortes de línea pensados para
 * párrafos. Sin esto, el texto justificado de tesis y sentencias deja huecos
 * enormes entre palabras en la columna angosta de un teléfono.
 */
private val Lectura = TextStyle(
    localeList = LocaleList("es-MX"),
    hyphens = Hyphens.Auto,
    lineBreak = LineBreak.Paragraph
)

/** Tipografía escalable por el usuario (fontScale en Settings). */
fun appTypography(scale: Float): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = TituloSerif,
        fontSize = 28.sp * scale, lineHeight = 34.sp * scale,
        fontWeight = FontWeight.SemiBold
    ),
    headlineMedium = TextStyle(
        fontFamily = TituloSerif,
        fontSize = 24.sp * scale, lineHeight = 30.sp * scale,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontFamily = TituloSerif,
        fontSize = 22.sp * scale, lineHeight = 28.sp * scale,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp * scale, lineHeight = 22.sp * scale,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp * scale, lineHeight = 20.sp * scale,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp * scale, lineHeight = 26.sp * scale
    ).merge(Lectura),
    bodyMedium = TextStyle(
        fontSize = 14.sp * scale, lineHeight = 21.sp * scale
    ).merge(Lectura),
    bodySmall = TextStyle(
        fontSize = 12.sp * scale, lineHeight = 17.sp * scale
    ).merge(Lectura),
    labelLarge = TextStyle(
        fontSize = 14.sp * scale, fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1f.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp * scale, fontWeight = FontWeight.Medium,
        letterSpacing = 0.1f.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp * scale, lineHeight = 15.sp * scale,
        fontWeight = FontWeight.Medium, letterSpacing = 0.2f.sp
    )
)

/** Rubro de una tesis o título de un asunto. */
val Typography.rubro: TextStyle
    get() = titleMedium.copy(fontFamily = TextoSerif, fontSize = titleMedium.fontSize * 1.06f, lineHeight = titleMedium.lineHeight * 1.06f)

/** Texto íntegro de tesis, ejecutorias y votos. */
val Typography.lectura: TextStyle
    get() = bodyLarge.copy(fontFamily = TextoSerif, fontSize = bodyLarge.fontSize * 1.06f, lineHeight = bodyLarge.lineHeight * 1.06f)

/** Tipografía monoespaciada para el registro de red. */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 10.5f.sp,
    lineHeight = 15.sp
)
