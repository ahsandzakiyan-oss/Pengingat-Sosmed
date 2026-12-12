package id.asjelita.lessaddiction.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.asjelita.lessaddiction.domain.model.ThemeMode

/** Warna khusus LessAddiction di luar skema Material. */
@Immutable
data class LaColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val track: Color,
    val positive: Color,
    val warning: Color,
)

val DarkLa = LaColors(
    background = Color(0xFF0A0A0A),
    surface = Color(0xFF171717),
    card = Color(0xFF202020),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA3A3A3),
    border = Color(0xFF2E2E2E),
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF0A0A0A),
    track = Color(0xFF2E2E2E),
    positive = Color(0xFFD4D4D4),
    warning = Color(0xFFFFFFFF),
)

val LightLa = LaColors(
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFF2F2F2),
    card = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF0A0A0A),
    textSecondary = Color(0xFF616161),
    border = Color(0xFFE3E3E3),
    accent = Color(0xFF0A0A0A),
    onAccent = Color(0xFFFFFFFF),
    track = Color(0xFFE6E6E6),
    positive = Color(0xFF404040),
    warning = Color(0xFF0A0A0A),
)

val LocalLaColors = staticCompositionLocalOf { DarkLa }

object La {
    val colors: LaColors
        @Composable get() = LocalLaColors.current
}

private val LaTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

private val LaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun LessAddictionTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val la = if (dark) DarkLa else LightLa
    val scheme = if (dark) {
        darkColorScheme(
            primary = la.accent, onPrimary = la.onAccent,
            background = la.background, onBackground = la.textPrimary,
            surface = la.background, onSurface = la.textPrimary,
            surfaceVariant = la.surface, onSurfaceVariant = la.textSecondary,
            surfaceContainer = la.surface, surfaceContainerHigh = la.card,
            outline = la.border, outlineVariant = la.border,
            secondaryContainer = la.card, onSecondaryContainer = la.textPrimary,
        )
    } else {
        lightColorScheme(
            primary = la.accent, onPrimary = la.onAccent,
            background = la.background, onBackground = la.textPrimary,
            surface = la.background, onSurface = la.textPrimary,
            surfaceVariant = la.surface, onSurfaceVariant = la.textSecondary,
            surfaceContainer = la.surface, surfaceContainerHigh = la.card,
            outline = la.border, outlineVariant = la.border,
            secondaryContainer = la.surface, onSecondaryContainer = la.textPrimary,
        )
    }
    CompositionLocalProvider(LocalLaColors provides la) {
        MaterialTheme(colorScheme = scheme, typography = LaTypography, shapes = LaShapes, content = content)
    }
}
