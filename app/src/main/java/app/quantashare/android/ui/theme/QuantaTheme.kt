package app.quantashare.android.ui.theme

import android.os.Build
import androidx.annotation.FontRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quantashare.android.R
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.Preferences

val LocalMotion = staticCompositionLocalOf { 300 }
val LocalOled = staticCompositionLocalOf { false }

// Each entry uses the original variable font's axes, rather than a synthesized bold face.
@OptIn(ExperimentalTextApi::class)
private fun googleSansFlex(opticalSize: Int, roundness: Float) =
    FontFamily(
        (100..900 step 100).map { weight ->
            Font(
                resId = R.font.google_sans_flex,
                weight = FontWeight(weight),
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(weight),
                        FontVariation.opticalSizing(opticalSize.sp),
                        FontVariation.Setting("ROND", roundness),
                    ),
            )
        },
    )

private val GoogleSansFlex = googleSansFlex(opticalSize = 18, roundness = 30f)
private val GoogleSansFlexDisplay = googleSansFlex(opticalSize = 36, roundness = 60f)

// These are the four weights used by our text styles, supported by every bundled family.
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes resource: Int) =
    FontFamily(
        (400..700 step 100).map { weight ->
            Font(
                resId = resource,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )

private val Inter = variableFamily(R.font.inter)
private val DmSans = variableFamily(R.font.dm_sans)
private val Manrope = variableFamily(R.font.manrope)
private val Nunito = variableFamily(R.font.nunito)
private val Lora = variableFamily(R.font.lora)
private val SourceSans3 = variableFamily(R.font.source_sans_3)
private val Rubik = variableFamily(R.font.rubik)

fun AppFont.family(): FontFamily =
    when (this) {
        AppFont.FLEX -> GoogleSansFlex
        AppFont.SYSTEM -> FontFamily.Default
        AppFont.SERIF -> FontFamily.Serif
        AppFont.INTER -> Inter
        AppFont.DM_SANS -> DmSans
        AppFont.MANROPE -> Manrope
        AppFont.NUNITO -> Nunito
        AppFont.LORA -> Lora
        AppFont.SOURCE_SANS_3 -> SourceSans3
        AppFont.RUBIK -> Rubik
    }

private fun typography(
    font: AppFont,
    display: FontFamily = if (font == AppFont.FLEX) GoogleSansFlexDisplay else font.family(),
) =
    Typography(
        fontFamily = font.family(),
        displayLarge =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.Bold,
                fontSize = 57.sp,
                lineHeight = 64.sp,
                letterSpacing = (-0.5).sp,
            ),
        displayMedium =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.Bold,
                fontSize = 45.sp,
                lineHeight = 52.sp,
                letterSpacing = (-0.4).sp,
            ),
        displaySmall =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 44.sp,
                letterSpacing = (-0.3).sp,
            ),
        headlineLarge =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = display,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
                lineHeight = 32.sp,
            ),
        titleLarge =
            TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.1.sp,
            ),
        titleSmall =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        bodyLarge =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.2.sp,
            ),
        bodyMedium =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.2.sp,
            ),
        bodySmall =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp,
            ),
        labelLarge =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        labelMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp,
            ),
        labelSmall =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp,
            ),
    )

// Quanta's blue and violet identity remains the fallback on devices without wallpaper colours.
private val Light =
    lightColorScheme(
        primary = Color(0xFF3657D5),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDDE5FF),
        onPrimaryContainer = Color(0xFF1E377C),
        secondary = Color(0xFF53617D),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDCE5F9),
        onSecondaryContainer = Color(0xFF25324B),
        tertiary = Color(0xFF7955A5),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFEFDBFF),
        onTertiaryContainer = Color(0xFF593787),
        background = Color(0xFFF8F9FF),
        onBackground = Color(0xFF191C26),
        surface = Color(0xFFF8F9FF),
        onSurface = Color(0xFF191C26),
        surfaceVariant = Color(0xFFE1E2EF),
        onSurfaceVariant = Color(0xFF444654),
        outline = Color(0xFF747784),
        outlineVariant = Color(0xFFC5C6D4),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF1F3FC),
        surfaceContainer = Color(0xFFEBEDF7),
        surfaceContainerHigh = Color(0xFFE5E7F1),
        surfaceContainerHighest = Color(0xFFDFE2ED),
        surfaceBright = Color(0xFFF8F9FF),
        surfaceDim = Color(0xFFD8DBE6),
        inverseSurface = Color(0xFF2E303B),
        inverseOnSurface = Color(0xFFF0F0FC),
        inversePrimary = Color(0xFFB4C5FF),
        surfaceTint = Color(0xFF3657D5),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        primaryFixed = Color(0xFFDDE5FF),
        primaryFixedDim = Color(0xFFB4C5FF),
        onPrimaryFixed = Color(0xFF00164E),
        onPrimaryFixedVariant = Color(0xFF1E377C),
        secondaryFixed = Color(0xFFDCE5F9),
        secondaryFixedDim = Color(0xFFBAC6E0),
        onSecondaryFixed = Color(0xFF101B32),
        onSecondaryFixedVariant = Color(0xFF3C4964),
        tertiaryFixed = Color(0xFFEFDBFF),
        tertiaryFixedDim = Color(0xFFD4B7F5),
        onTertiaryFixed = Color(0xFF2C0F48),
        onTertiaryFixedVariant = Color(0xFF603E8C),
    )
private val Dark =
    darkColorScheme(
        primary = Color(0xFFB4C5FF),
        onPrimary = Color(0xFF002B80),
        primaryContainer = Color(0xFF2944A2),
        onPrimaryContainer = Color(0xFFDDE5FF),
        secondary = Color(0xFFBAC6E0),
        onSecondary = Color(0xFF25324B),
        secondaryContainer = Color(0xFF3C4964),
        onSecondaryContainer = Color(0xFFDCE5F9),
        tertiary = Color(0xFFD4B7F5),
        onTertiary = Color(0xFF45275F),
        tertiaryContainer = Color(0xFF603E8C),
        onTertiaryContainer = Color(0xFFEFDBFF),
        background = Color.Black,
        onBackground = Color(0xFFE3E5F1),
        surface = Color.Black,
        onSurface = Color(0xFFE3E5F1),
        surfaceVariant = Color(0xFF444654),
        onSurfaceVariant = Color(0xFFC5C6D4),
        outline = Color(0xFF8F919F),
        outlineVariant = Color(0xFF444654),
        surfaceContainerLowest = Color(0xFF090B13),
        surfaceContainerLow = Color(0xFF131620),
        surfaceContainer = Color(0xFF1B1E29),
        surfaceContainerHigh = Color(0xFF252834),
        surfaceContainerHighest = Color(0xFF30333F),
        surfaceBright = Color(0xFF363943),
        surfaceDim = Color.Black,
        inverseSurface = Color(0xFFE3E5F1),
        inverseOnSurface = Color(0xFF2E303B),
        inversePrimary = Color(0xFF3657D5),
        surfaceTint = Color(0xFFB4C5FF),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        primaryFixed = Light.primaryFixed,
        primaryFixedDim = Light.primaryFixedDim,
        onPrimaryFixed = Light.onPrimaryFixed,
        onPrimaryFixedVariant = Light.onPrimaryFixedVariant,
        secondaryFixed = Light.secondaryFixed,
        secondaryFixedDim = Light.secondaryFixedDim,
        onSecondaryFixed = Light.onSecondaryFixed,
        onSecondaryFixedVariant = Light.onSecondaryFixedVariant,
        tertiaryFixed = Light.tertiaryFixed,
        tertiaryFixedDim = Light.tertiaryFixedDim,
        onTertiaryFixed = Light.onTertiaryFixed,
        onTertiaryFixedVariant = Light.onTertiaryFixedVariant,
    )

private val ExpressiveShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
        largeIncreased = RoundedCornerShape(28.dp),
        extraLargeIncreased = RoundedCornerShape(36.dp),
        extraExtraLarge = RoundedCornerShape(48.dp),
    )

private object ReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@Composable
fun paletteColors(palette: Palette, dark: Boolean): ColorScheme {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current, palette, dark) {
        if (palette == Palette.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) {
                dynamicDarkColorScheme(context).copy(
                    background = Color.Black,
                    surface = Color.Black,
                    surfaceDim = Color.Black,
                )
            } else dynamicLightColorScheme(context)
        } else {
            val base = if (dark) Dark else Light
            base.withPalette(palette, dark)
        }
    }
}

@Composable
fun QuantaTheme(preferences: Preferences = Preferences(), content: @Composable () -> Unit) {
    val dark =
        when (preferences.theme) {
            AppTheme.SYSTEM -> isSystemInDarkTheme()
            AppTheme.OLED -> true
            AppTheme.LIGHT -> false
        }
    ProvideAppearance { appearance ->
        val reduced = preferences.reduceMotion || !android.animation.ValueAnimator.areAnimatorsEnabled()
        val duration = if (reduced) 0 else 300
        val target = paletteColors(appearance.palette, dark)
        // Cross-fading between dark and light passes through unreadable grey-on-grey.
        // Restart only the colour animation on a brightness change, retaining screen state.
        val scheme = if (reduced) target else key(dark) { animatedColorScheme(target, duration) }
        CompositionLocalProvider(LocalMotion provides duration, LocalOled provides dark) {
            MaterialExpressiveTheme(
                colorScheme = scheme,
                motionScheme = if (reduced) ReducedMotionScheme else MotionScheme.expressive(),
                shapes = ExpressiveShapes,
                typography = remember(appearance.font) { typography(appearance.font) },
                content = content,
            )
        }
    }
}

@Composable
private fun animatedColorScheme(target: ColorScheme, duration: Int): ColorScheme {
    @Composable
    fun smooth(color: Color): Color {
        val value by
            animateColorAsState(
                color,
                tween(duration, easing = FastOutSlowInEasing),
                label = "Theme colour",
            )
        return value
    }
    return target.copy(
        primary = smooth(target.primary),
        onPrimary = smooth(target.onPrimary),
        primaryContainer = smooth(target.primaryContainer),
        onPrimaryContainer = smooth(target.onPrimaryContainer),
        secondary = smooth(target.secondary),
        onSecondary = smooth(target.onSecondary),
        secondaryContainer = smooth(target.secondaryContainer),
        onSecondaryContainer = smooth(target.onSecondaryContainer),
        tertiary = smooth(target.tertiary),
        onTertiary = smooth(target.onTertiary),
        tertiaryContainer = smooth(target.tertiaryContainer),
        onTertiaryContainer = smooth(target.onTertiaryContainer),
        background = smooth(target.background),
        onBackground = smooth(target.onBackground),
        surface = smooth(target.surface),
        onSurface = smooth(target.onSurface),
        surfaceVariant = smooth(target.surfaceVariant),
        onSurfaceVariant = smooth(target.onSurfaceVariant),
        outline = smooth(target.outline),
        outlineVariant = smooth(target.outlineVariant),
        surfaceContainerLowest = smooth(target.surfaceContainerLowest),
        surfaceContainerLow = smooth(target.surfaceContainerLow),
        surfaceContainer = smooth(target.surfaceContainer),
        surfaceContainerHigh = smooth(target.surfaceContainerHigh),
        surfaceContainerHighest = smooth(target.surfaceContainerHighest),
        surfaceBright = smooth(target.surfaceBright),
        surfaceDim = smooth(target.surfaceDim),
        inverseSurface = smooth(target.inverseSurface),
        inverseOnSurface = smooth(target.inverseOnSurface),
        inversePrimary = smooth(target.inversePrimary),
        surfaceTint = smooth(target.surfaceTint),
        error = smooth(target.error),
        onError = smooth(target.onError),
        errorContainer = smooth(target.errorContainer),
        onErrorContainer = smooth(target.onErrorContainer),
        scrim = smooth(target.scrim),
        primaryFixed = smooth(target.primaryFixed),
        primaryFixedDim = smooth(target.primaryFixedDim),
        onPrimaryFixed = smooth(target.onPrimaryFixed),
        onPrimaryFixedVariant = smooth(target.onPrimaryFixedVariant),
        secondaryFixed = smooth(target.secondaryFixed),
        secondaryFixedDim = smooth(target.secondaryFixedDim),
        onSecondaryFixed = smooth(target.onSecondaryFixed),
        onSecondaryFixedVariant = smooth(target.onSecondaryFixedVariant),
        tertiaryFixed = smooth(target.tertiaryFixed),
        tertiaryFixedDim = smooth(target.tertiaryFixedDim),
        onTertiaryFixed = smooth(target.onTertiaryFixed),
        onTertiaryFixedVariant = smooth(target.onTertiaryFixedVariant),
    )
}
