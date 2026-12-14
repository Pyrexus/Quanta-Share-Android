package app.quantashare.android.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Each row runs from dark ink to pale fill. The same tones back both brightness modes
// so that the swatches in Appearance also match the actual buttons and cards.
private class Tones(ink: Long, deep: Long, base: Long, bright: Long, pale: Long) {
    val ink = Color(ink)
    val deep = Color(deep)
    val base = Color(base)
    val bright = Color(bright)
    val pale = Color(pale)
}

private data class Accents(val primary: Tones, val secondary: Tones, val tertiary: Tones)

internal fun ColorScheme.withPalette(palette: Palette, dark: Boolean): ColorScheme {
    val (p, s, t) =
        when (palette) {
            Palette.WALLPAPER, Palette.QUANTA -> return this
            Palette.LAGOON ->
                Accents(
                    Tones(0xFF0D362B, 0xFF175944, 0xFF18674F, 0xFF88DFB7, 0xFFC2F3D9),
                    Tones(0xFF10384C, 0xFF214E69, 0xFF326784, 0xFF98D5F6, 0xFFCDEBFF),
                    Tones(0xFF46310C, 0xFF604314, 0xFF805F20, 0xFFF3CD84, 0xFFFFE7B2),
                )
            Palette.ORCHID ->
                Accents(
                    Tones(0xFF33204D, 0xFF533484, 0xFF6D48A7, 0xFFD1B4FF, 0xFFE9DBFF),
                    Tones(0xFF4A1D38, 0xFF6C2C53, 0xFF924775, 0xFFF9B3D5, 0xFFFFDAEB),
                    Tones(0xFF0D3751, 0xFF234B69, 0xFF336582, 0xFF9FD8FC, 0xFFCCEFFF),
                )
            Palette.SUNSET ->
                Accents(
                    Tones(0xFF4D251B, 0xFF743726, 0xFFA0442B, 0xFFFFAC91, 0xFFFFDACB),
                    Tones(0xFF472D0C, 0xFF694209, 0xFF825916, 0xFFF5CB83, 0xFFFFE4B6),
                    Tones(0xFF0B3937, 0xFF165451, 0xFF176A63, 0xFF84DAD0, 0xFFB7F1E7),
                )
            Palette.GOLD ->
                Accents(
                    Tones(0xFF281C00, 0xFF594000, 0xFF775100, 0xFFFFD465, 0xFFFFE3A0),
                    Tones(0xFF201E1A, 0xFF39362F, 0xFF282620, 0xFFFFF9EE, 0xFFF2E6CF),
                    Tones(0xFF382005, 0xFF5F3712, 0xFF854C0E, 0xFFFFBE77, 0xFFFFDFB8),
                )
        }
    fun tint(surface: Color) = lerp(surface, if (dark) p.ink else p.pale, 0.16f)
    val canvas = if (dark) Color.Black else lerp(Color.White, p.pale, .09f)
    return copy(
        primary = if (dark) p.bright else p.base,
        onPrimary = if (dark) p.ink else Color.White,
        primaryContainer = if (dark) p.deep else p.pale,
        onPrimaryContainer = if (dark) p.pale else p.ink,
        secondary = if (dark) s.bright else s.base,
        onSecondary = if (dark) s.ink else Color.White,
        secondaryContainer = if (dark) s.deep else s.pale,
        onSecondaryContainer = if (dark) s.pale else s.ink,
        tertiary = if (dark) t.bright else t.base,
        onTertiary = if (dark) t.ink else Color.White,
        tertiaryContainer = if (dark) t.deep else t.pale,
        onTertiaryContainer = if (dark) t.pale else t.ink,
        background = canvas,
        surface = canvas,
        surfaceBright = tint(surfaceBright),
        surfaceDim = if (dark) Color.Black else tint(surfaceDim),
        surfaceVariant = tint(surfaceVariant),
        surfaceContainerLowest = if (dark) tint(surfaceContainerLowest) else Color.White,
        surfaceContainerLow = tint(surfaceContainerLow),
        surfaceContainer = tint(surfaceContainer),
        surfaceContainerHigh = tint(surfaceContainerHigh),
        surfaceContainerHighest = tint(surfaceContainerHighest),
        surfaceTint = if (dark) p.bright else p.base,
        inversePrimary = if (dark) p.base else p.bright,
        primaryFixed = p.pale,
        primaryFixedDim = p.bright,
        onPrimaryFixed = p.ink,
        onPrimaryFixedVariant = p.deep,
        secondaryFixed = s.pale,
        secondaryFixedDim = s.bright,
        onSecondaryFixed = s.ink,
        onSecondaryFixedVariant = s.deep,
        tertiaryFixed = t.pale,
        tertiaryFixedDim = t.bright,
        onTertiaryFixed = t.ink,
        onTertiaryFixedVariant = t.deep,
    ).let { if (palette == Palette.GOLD) it.goldSurfaces(dark) else it }
}

private fun ColorScheme.goldSurfaces(dark: Boolean): ColorScheme {
    fun tone(light: Long, oled: Long) = Color(if (dark) oled else light)
    val canvas = if (dark) Color.Black else Color(0xFFFFFCF5)
    val ink = if (dark) Color.White else Color(0xFF161410)
    return copy(
        background = canvas,
        surface = canvas,
        onBackground = ink,
        onSurface = ink,
        surfaceBright = tone(0xFFFFFFFF, 0xFF433B2E),
        surfaceDim = tone(0xFFE5DECF, 0xFF000000),
        surfaceContainerLowest = tone(0xFFFFFFFF, 0xFF0C0B09),
        surfaceContainerLow = tone(0xFFFAF2E1, 0xFF171510),
        surfaceContainer = tone(0xFFF4E9D3, 0xFF201D17),
        surfaceContainerHigh = tone(0xFFEFE2C8, 0xFF2D2920),
        surfaceContainerHighest = tone(0xFFE9DBC2, 0xFF383228),
        surfaceVariant = tone(0xFFEDE2CB, 0xFF494337),
        onSurfaceVariant = tone(0xFF524732, 0xFFDFD4BE),
        outline = tone(0xFF806D45, 0xFFAF9972),
        outlineVariant = tone(0xFFD3BE92, 0xFF5D4C2B),
        inverseSurface = ink,
        inverseOnSurface = canvas,
    )
}
