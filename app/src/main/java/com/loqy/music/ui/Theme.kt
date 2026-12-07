package com.loqy.music.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Estado de la paleta LOQY. Los colores de abajo (Bg, Panel, Ice…) se leen de aquí, así toda la
 * interfaz cambia sola entre modo oscuro/claro y entre colores de acento.
 */
object Palette {
    var dark by mutableStateOf(true)
        private set
    var accentIndex by mutableIntStateOf(0)
        private set

    fun apply(dark: Boolean, accent: Int) {
        this.dark = dark
        this.accentIndex = accent.coerceIn(0, ACCENTS.lastIndex)
    }
}

/** Colores de acento disponibles: nombre, versión para fondo oscuro y versión para fondo claro. */
class AccentOption(val name: String, val onDark: Color, val onLight: Color)

val ACCENTS = listOf(
    AccentOption("Cian", Color(0xFF00B8D4), Color(0xFF00899E)),
    AccentOption("Azul", Color(0xFF168FFF), Color(0xFF0B6FD6)),
    AccentOption("Aqua", Color(0xFF5CE1E6), Color(0xFF00959C)),
    AccentOption("Índigo", Color(0xFF6C8CFF), Color(0xFF3D5AD6))
)

// Paleta LOQY: fondo azul noche, cian y azul eléctrico (modo oscuro por defecto).
val Bg: Color get() = if (Palette.dark) Color(0xFF090E15) else Color(0xFFF4F8FB)
val Panel: Color get() = if (Palette.dark) Color(0xFF121E29) else Color(0xFFFFFFFF)
val Raised: Color get() = if (Palette.dark) Color(0xFF1B2B38) else Color(0xFFE4EDF3)
val Ice: Color get() = if (Palette.dark) Color(0xFFE8F8FF) else Color(0xFF0B1722)
val Muted: Color get() = if (Palette.dark) Color(0xFF9CAEBB) else Color(0xFF566B7A)
val SoftBorder: Color get() = if (Palette.dark) Color(0xFF29404E) else Color(0xFFC9D8E2)
val Cyan: Color
    get() = ACCENTS[Palette.accentIndex].let { if (Palette.dark) it.onDark else it.onLight }
val Blue = Color(0xFF168FFF)

/** Color de texto/íconos sobre fondos que siempre son oscuros (tarjetas de color, degradados). */
val OnDark = Color(0xFFE8F8FF)

// Tonos derivados de la misma familia, usados solo en degradados y tarjetas (siempre oscuros).
val Teal = Color(0xFF144D65)
val Navy = Color(0xFF10294F)
val Steel = Color(0xFF254B83)
val Lagoon = Color(0xFF1B6172)

private fun buildScheme(): ColorScheme = if (Palette.dark) {
    darkColorScheme(
        primary = Cyan, onPrimary = Bg,
        secondary = Blue, onSecondary = Bg,
        tertiary = Blue,
        background = Bg, onBackground = Ice,
        surface = Panel, onSurface = Ice,
        surfaceVariant = Raised, onSurfaceVariant = Muted,
        surfaceContainerLowest = Bg, surfaceContainerLow = Panel,
        surfaceContainer = Raised, surfaceContainerHigh = Raised, surfaceContainerHighest = Raised,
        secondaryContainer = Raised, onSecondaryContainer = Ice,
        outline = SoftBorder, outlineVariant = SoftBorder
    )
} else {
    lightColorScheme(
        primary = Cyan, onPrimary = Color.White,
        secondary = Blue, onSecondary = Color.White,
        tertiary = Blue,
        background = Bg, onBackground = Ice,
        surface = Panel, onSurface = Ice,
        surfaceVariant = Raised, onSurfaceVariant = Muted,
        surfaceContainerLowest = Bg, surfaceContainerLow = Panel,
        surfaceContainer = Raised, surfaceContainerHigh = Raised, surfaceContainerHighest = Raised,
        secondaryContainer = Raised, onSecondaryContainer = Ice,
        outline = SoftBorder, outlineVariant = SoftBorder
    )
}

private val typography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun LoqyTheme(
    textScale: Float = 1f,
    dark: Boolean = true,
    accent: Int = 0,
    content: @Composable () -> Unit
) {
    // Se aplica antes de que cualquier pantalla lea los colores.
    remember(dark, accent) { Palette.apply(dark, accent) }
    val scheme = remember(dark, accent) { buildScheme() }
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * textScale)) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
    }
}
