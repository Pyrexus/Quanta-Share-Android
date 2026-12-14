package app.quantashare.android.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.edit

enum class Palette(val label: String) {
    WALLPAPER("Wallpaper"),
    QUANTA("Slate"),
    LAGOON("Sage"),
    ORCHID("Lavender"),
    SUNSET("Clay"),
    GOLD("Gold"),
}

enum class AppFont(val label: String) {
    FLEX("Google Sans Flex"),
    SYSTEM("System"),
    SERIF("Serif"),
    INTER("Inter"),
    DM_SANS("DM Sans"),
    MANROPE("Manrope"),
    NUNITO("Nunito"),
    LORA("Lora"),
    SOURCE_SANS_3("Source Sans 3"),
    RUBIK("Rubik"),
}

data class Appearance(
    val palette: Palette =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Palette.WALLPAPER else Palette.QUANTA,
    val font: AppFont = AppFont.FLEX,
)

val LocalAppearance = compositionLocalOf { Appearance() }
val LocalSetAppearance = staticCompositionLocalOf<(Appearance) -> Unit> { {} }

private fun SharedPreferences.readAppearance(): Appearance {
    val values = all
    val defaults = Appearance()
    return Appearance(
        palette = Palette.entries.firstOrNull { it.name == values["palette"] } ?: defaults.palette,
        font = AppFont.entries.firstOrNull { it.name == values["font"] } ?: defaults.font,
    )
}

// Keep cosmetic choices local to the device, independent of account and transfer history.
@Composable
internal fun ProvideAppearance(content: @Composable (Appearance) -> Unit) {
    if (LocalInspectionMode.current) {
        val preview = Appearance(palette = Palette.QUANTA)
        CompositionLocalProvider(LocalAppearance provides preview) { content(preview) }
        return
    }
    val context = LocalContext.current
    val store = remember(context) {
        context.getSharedPreferences("quanta.appearance", Context.MODE_PRIVATE)
    }
    var appearance by remember(store) { mutableStateOf(store.readAppearance()) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            appearance = prefs.readAppearance()
        }
        store.registerOnSharedPreferenceChangeListener(listener)
        // Discard removed appearance options. Device Reduce motion is stored separately
        // in Preferences and continues to be handled by QuantaTheme.
        if (store.contains("glass") || store.contains("reduceMotion")) {
            store.edit().remove("glass").remove("reduceMotion").apply()
        }
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val save = remember(store) {
        { value: Appearance ->
            store.edit {
                putString("palette", value.palette.name)
                putString("font", value.font.name)
            }
        }
    }
    CompositionLocalProvider(LocalAppearance provides appearance, LocalSetAppearance provides save) {
        content(appearance)
    }
}
