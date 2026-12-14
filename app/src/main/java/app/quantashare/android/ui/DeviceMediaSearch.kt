package app.quantashare.android.ui

import android.content.ContentUris
import android.content.Context
import android.os.CancellationSignal
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import app.quantashare.android.util.FileRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal data class DeviceMediaResult(
    val files: List<SearchItem> = emptyList(),
    val partial: Boolean = false,
)

private val mediaColumns = arrayOf(
    MediaColumns._ID, MediaColumns.DISPLAY_NAME, MediaColumns.MIME_TYPE,
    MediaColumns.SIZE, MediaColumns.DATE_MODIFIED,
)

/** Query metadata only. Android also applies the user's selected-photo access to these collections. */
internal suspend fun Context.searchDeviceMedia(query: String, access: MediaAccess): DeviceMediaResult =
    withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            continuation.resumeWith(runCatching { queryDeviceMedia(query.trim(), access, signal) })
        }
    }

private fun Context.queryDeviceMedia(
    query: String,
    access: MediaAccess,
    signal: CancellationSignal,
): DeviceMediaResult {
    // The external collections include shared storage on all attached volumes.
    val collections = buildList {
        if (access.images) add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        if (access.videos) add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        if (access.audio) add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
    }
    // Use LIKE only to narrow candidates. Check literal wildcard characters and Unicode below.
    val pattern = query.takeIf { it.isNotEmpty() && it.all { ch -> ch.code < 128 } }?.replace('%', '_')
    val selection = pattern?.let { "${MediaColumns.DISPLAY_NAME} LIKE ?" }
    val args = pattern?.let { arrayOf("%$it%") }
    val files = mutableListOf<SearchItem>()
    var partial = false
    for (collection in collections) {
        signal.throwIfCanceled()
        try {
            val cursor = contentResolver.query(collection, mediaColumns, selection, args, null, signal)
            if (cursor == null) {
                partial = true
                continue
            }
            cursor.use {
                val id = it.getColumnIndexOrThrow(MediaColumns._ID)
                val name = it.getColumnIndexOrThrow(MediaColumns.DISPLAY_NAME)
                val mime = it.getColumnIndexOrThrow(MediaColumns.MIME_TYPE)
                val size = it.getColumnIndexOrThrow(MediaColumns.SIZE)
                val modified = it.getColumnIndexOrThrow(MediaColumns.DATE_MODIFIED)
                while (it.moveToNext()) {
                    signal.throwIfCanceled()
                    val displayName = it.getString(name) ?: continue
                    if (!displayName.contains(query, ignoreCase = true)) continue
                    val uri = ContentUris.withAppendedId(collection, it.getLong(id)).toString()
                    files += SearchItem(
                        id = uri,
                        name = FileRules.name(displayName),
                        mime = FileRules.mime(it.getString(mime)),
                        size = if (it.isNull(size)) -1L else it.getLong(size),
                        time = it.getLong(modified) * 1000L,
                        source = "This device",
                        device = true,
                        document = uri,
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            signal.throwIfCanceled()
            partial = true
        }
    }
    return DeviceMediaResult(files, partial)
}
