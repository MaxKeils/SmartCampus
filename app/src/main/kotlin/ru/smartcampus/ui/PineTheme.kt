package ru.smartcampus.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.R
import ru.smartcampus.domain.Theme

internal val darkPaper: Boolean
    @Composable get() = MaterialTheme.colorScheme.background.luminance() < .5f

private fun variableFamily(resource: Int) = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(resource, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)
val Golos = variableFamily(R.font.golostext)
val Geologica = variableFamily(R.font.geologica)
val Caveat = variableFamily(R.font.caveat)
val Pine = Color(0xFF0C3029)
val Mint = Color(0xFFAEEDC5)
private val ink = Color(0xFF132D27)
private val paper = Color(0xFFF8F9F3)
private val green = Color(0xFF11644F)
private val snow = Color(0xFFF4F8F0)

private val dayScheme = lightColorScheme(
    primary = green, onPrimary = Color.White, secondary = green, onSecondary = Color.White,
    primaryContainer = Mint, onPrimaryContainer = Pine, secondaryContainer = Color(0xFFE0F4E9),
    onSecondaryContainer = green, tertiary = Color(0xFF9F451E), tertiaryContainer = Color(0xFFFFE9D7),
    background = paper, onBackground = ink, surface = Color(0xFFFFFEFA), onSurface = ink,
    surfaceVariant = Color(0xFFE8EEE6), onSurfaceVariant = Color(0xFF55695F),
    outline = Color(0xFF738C81), outlineVariant = ink.copy(alpha = .14f),
    error = Color(0xFFAB3816), errorContainer = Color(0xFFFFE9D7), surfaceTint = Color.Transparent,
)
private val nightScheme = darkColorScheme(
    primary = Mint, onPrimary = Pine, secondary = Color(0xFFB6F6CB), onSecondary = Pine,
    primaryContainer = Color(0xFF234438), onPrimaryContainer = Mint,
    secondaryContainer = Color(0xFF1E3D33), onSecondaryContainer = Mint,
    tertiary = Color(0xFFFFC191), tertiaryContainer = Color(0xFF463429),
    background = Color(0xFF0D1917), onBackground = snow, surface = Color(0xFF182A25),
    onSurface = snow, surfaceVariant = Color(0xFF213830), onSurfaceVariant = Color(0xFFAEC3B9),
    outline = Color(0xFF789285), outlineVariant = snow.copy(alpha = .16f),
    error = Color(0xFFFFC191), errorContainer = Color(0xFF463429), surfaceTint = Color.Transparent,
)

private fun style(size: Int, line: Int, weight: Int = 400, heading: Boolean = false) = TextStyle(
    fontFamily = if (heading) Geologica else Golos, fontSize = size.sp,
    fontWeight = FontWeight(weight), lineHeight = line.sp,
    letterSpacing = (if (heading) -size * .035 else -size * .012).sp,
)
private val text = Typography(
    headlineLarge = style(36, 40, 700, true), headlineMedium = style(29, 34, 700, true),
    headlineSmall = style(24, 28, 650, true), titleLarge = style(21, 26, 600, true),
    titleMedium = style(17, 21, 600), titleSmall = style(15, 19, 600),
    bodyLarge = style(16, 20), bodyMedium = style(14, 18), bodySmall = style(13, 16),
    labelLarge = style(16, 20, 600), labelMedium = style(14, 18, 550), labelSmall = style(12, 15, 550),
)
@Composable
fun PineTheme(theme: Theme, content: @Composable () -> Unit) {
    val night = theme == Theme.Night || (theme == Theme.System && isSystemInDarkTheme())
    CompositionLocalProvider(LocalCampusImages provides remember { CampusImages() }) {
        MaterialTheme(colorScheme = if (night) nightScheme else dayScheme, typography = text, content = content)
    }
}

@Composable
fun Modifier.notebook(): Modifier {
    val color = MaterialTheme.colorScheme.onBackground.copy(alpha = .04f)
    return drawBehind {
        val step = 22.dp.toPx()
        for (i in 0..(size.width / step).toInt()) {
            drawLine(color, Offset(i * step, 0f), Offset(i * step, size.height), 1.dp.toPx())
        }
        for (i in 0..(size.height / step).toInt()) {
            drawLine(color, Offset(0f, i * step), Offset(size.width, i * step), 1.dp.toPx())
        }
    }
}
