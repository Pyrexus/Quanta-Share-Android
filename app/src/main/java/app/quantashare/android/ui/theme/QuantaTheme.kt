package app.quantashare.android.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quantashare.android.R
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.Preferences

val LocalMotion = staticCompositionLocalOf { 300 }
val LocalOled = staticCompositionLocalOf { false }
private val Sora = FontFamily(Font(R.font.sora), Font(R.font.sora, FontWeight.SemiBold), Font(R.font.sora, FontWeight.Bold))
private val Inter = FontFamily(Font(R.font.inter), Font(R.font.inter, FontWeight.Medium), Font(R.font.inter, FontWeight.SemiBold))
private val Hero = FontFamily(Font(R.font.sora_extrabold, FontWeight.ExtraBold))
private val Type = Typography(
    displaySmall = TextStyle(fontFamily = Hero, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 45.sp, letterSpacing = (-1.6).sp),
    headlineLarge = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 32.sp, letterSpacing = (-0.7).sp),
    headlineSmall = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 29.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)
private val Light = lightColorScheme(
    primary = Color(0xFF3657D5), onPrimary = Color.White, primaryContainer = Color(0xFFE3E9FF), onPrimaryContainer = Color(0xFF203775),
    secondary = Color(0xFF424E68), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE5F3), onSecondaryContainer = Color(0xFF26344E),
    tertiary = Color(0xFF7955BB), tertiaryContainer = Color(0xFFF0E7FF), onTertiaryContainer = Color(0xFF503278),
    background = Color(0xFFEDF1F8), onBackground = Color(0xFF111C30), surface = Color(0xFFEDF1F8), onSurface = Color(0xFF111C30),
    surfaceVariant = Color(0xFFDDE5F1), onSurfaceVariant = Color(0xFF45516A), outline = Color(0xFF64718A), outlineVariant = Color(0xFFAEBBD0),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFE5ECF7),
    surfaceContainerHigh = Color(0xFFDBE5F5), surfaceContainerHighest = Color(0xFFCFDDEF), error = Color(0xFFAE302E), errorContainer = Color(0xFFFFEAE8), onErrorContainer = Color(0xFF7C2220),
)
private val Oled = darkColorScheme(
    primary = Color(0xFFA9BDFF), onPrimary = Color(0xFF122450), primaryContainer = Color(0xFF202E50), onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = Color(0xFFB8C3DC), onSecondary = Color(0xFF19243B), secondaryContainer = Color(0xFF222B3D), onSecondaryContainer = Color(0xFFDFE5F3),
    tertiary = Color(0xFFD3B8FF), tertiaryContainer = Color(0xFF332645), onTertiaryContainer = Color(0xFFEFDFFF),
    background = Color.Black, onBackground = Color(0xFFF2F5FC), surface = Color.Black, onSurface = Color(0xFFF2F5FC),
    surfaceVariant = Color(0xFF242B39), onSurfaceVariant = Color(0xFFADB8CC), outline = Color(0xFF748198), outlineVariant = Color(0xFF293244),
    surfaceContainerLowest = Color(0xFF090C12), surfaceContainerLow = Color(0xFF10151E), surfaceContainer = Color(0xFF191F2C),
    surfaceContainerHigh = Color(0xFF232B3A), surfaceContainerHighest = Color(0xFF2B3547), error = Color(0xFFFFB4AA), errorContainer = Color(0xFF3E1917), onErrorContainer = Color(0xFFFFDAD6),
)

@Composable fun QuantaTheme(preferences: Preferences = Preferences(), content: @Composable () -> Unit) {
    val dark = when (preferences.theme) { AppTheme.SYSTEM -> isSystemInDarkTheme(); AppTheme.OLED -> true; AppTheme.LIGHT -> false }
    val duration = 400
    val target = if (dark) Oled else Light
    @Composable fun smooth(color: Color): Color {
        val value by animateColorAsState(color, tween(duration, easing = FastOutSlowInEasing), label = "Theme color")
        return value
    }
    val colors = target.copy(
        primary = smooth(target.primary), onPrimary = smooth(target.onPrimary), primaryContainer = smooth(target.primaryContainer), onPrimaryContainer = smooth(target.onPrimaryContainer),
        secondary = smooth(target.secondary), secondaryContainer = smooth(target.secondaryContainer), onSecondaryContainer = smooth(target.onSecondaryContainer),
        tertiaryContainer = smooth(target.tertiaryContainer), onTertiaryContainer = smooth(target.onTertiaryContainer),
        background = smooth(target.background), onBackground = smooth(target.onBackground), surface = smooth(target.surface), onSurface = smooth(target.onSurface),
        surfaceVariant = smooth(target.surfaceVariant), onSurfaceVariant = smooth(target.onSurfaceVariant), outline = smooth(target.outline), outlineVariant = smooth(target.outlineVariant),
        surfaceContainerLowest = smooth(target.surfaceContainerLowest), surfaceContainerLow = smooth(target.surfaceContainerLow), surfaceContainer = smooth(target.surfaceContainer),
        surfaceContainerHigh = smooth(target.surfaceContainerHigh), surfaceContainerHighest = smooth(target.surfaceContainerHighest),
    )
    CompositionLocalProvider(LocalMotion provides 300, LocalOled provides dark) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(18.dp), RoundedCornerShape(24.dp), RoundedCornerShape(30.dp)), typography = Type, content = content)
    }
}
