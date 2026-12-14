package app.quantashare.android.ui

import android.Manifest.permission
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

internal data class MediaAccess(
    val images: Boolean = false,
    val videos: Boolean = false,
    val audio: Boolean = false,
    val selectedOnly: Boolean = false,
) {
    val any: Boolean get() = images || videos || audio
    val full: Boolean get() = images && videos && audio && !selectedOnly
}

internal fun Context.mediaAccess(): MediaAccess {
    fun granted(name: String) = ContextCompat.checkSelfPermission(this, name) == PackageManager.PERMISSION_GRANTED
    if (Build.VERSION.SDK_INT < 33) {
        val read = granted(permission.READ_EXTERNAL_STORAGE)
        return MediaAccess(read, read, read)
    }
    val images = granted(permission.READ_MEDIA_IMAGES)
    val videos = granted(permission.READ_MEDIA_VIDEO)
    val selected = Build.VERSION.SDK_INT >= 34 && granted(permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return MediaAccess(
        images = images || selected,
        videos = videos || selected,
        audio = granted(permission.READ_MEDIA_AUDIO),
        selectedOnly = selected && !(images && videos),
    )
}

internal fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        permission.READ_MEDIA_IMAGES, permission.READ_MEDIA_VIDEO,
        permission.READ_MEDIA_VISUAL_USER_SELECTED, permission.READ_MEDIA_AUDIO,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        permission.READ_MEDIA_IMAGES, permission.READ_MEDIA_VIDEO, permission.READ_MEDIA_AUDIO,
    )
    else -> arrayOf(permission.READ_EXTERNAL_STORAGE)
}
