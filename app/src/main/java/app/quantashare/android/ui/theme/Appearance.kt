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
import androidx.core.content.edit

enum class Palette(val label: String) {
    WALLPAPER("Wallpaper"),
    QUANTA("Quanta"),
    LAGOON("Lagoon"),
    ORCHID("Orchid"),
    SUNSET("Sunset"),
}

enum class AppFont(val label: String) {
    FLEX("Google Sans Flex"),
    SYSTEM("System"),
    SERIF("Serif"),
}

enum class Glass(val label: String) {
    OFF("Off"),
    SOFT("Soft"),
    CLEAR("Clear"),
}

data class Appearance(
    val palette: Palette =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Palette.WALLPAPER else Palette.QUANTA,
    val font: AppFont = AppFont.FLEX,
    val glass: Glass = Glass.SOFT,
    val reduceMotion: Boolean = false,
)

val LocalAppearance = compositionLocalOf { Appearance() }
val LocalSetAppearance = staticCompositionLocalOf<(Appearance) -> Unit> { {} }

private fun SharedPreferences.readAppearance(): Appearance {
    val values = all
    val defaults = Appearance()
    return Appearance(
        palette = Palette.entries.firstOrNull { it.name == values["palette"] } ?: defaults.palette,
        font = AppFont.entries.firstOrNull { it.name == values["font"] } ?: defaults.font,
        glass = Glass.entries.firstOrNull { it.name == values["glass"] } ?: defaults.glass,
        reduceMotion = values["reduceMotion"] as? Boolean ?: defaults.reduceMotion,
    )
}

// Keep cosmetic choices local to the device, independent of account and transfer history.
@Composable
internal fun ProvideAppearance(content: @Composable (Appearance) -> Unit) {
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
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val save = remember(store) {
        { value: Appearance ->
            store.edit {
                putString("palette", value.palette.name)
                putString("font", value.font.name)
                putString("glass", value.glass.name)
                putBoolean("reduceMotion", value.reduceMotion)
            }
        }
    }
    CompositionLocalProvider(LocalAppearance provides appearance, LocalSetAppearance provides save) {
        content(appearance)
    }
}
