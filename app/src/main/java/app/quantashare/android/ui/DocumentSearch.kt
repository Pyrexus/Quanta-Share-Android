package app.quantashare.android.ui

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.quantashare.android.util.FileRules
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal data class SearchFolder(val uri: String, val name: String)
internal data class DocumentSearchResult(
    val files: List<SearchItem> = emptyList(),
    val folders: List<SearchFolder> = emptyList(),
    val partial: Boolean = false,
)

/** The system's persisted read grants are the source of truth. Never store a second list of paths. */
internal suspend fun ContentResolver.searchFolderGrant(uri: Uri, add: Boolean) = withContext(Dispatchers.IO) {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(uri))
    if (add) takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    else releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

private val columns = arrayOf(
    Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
)

/** Read metadata only, including for remote drives exposed by Android's document picker. */
internal suspend fun Context.searchDocuments(): DocumentSearchResult = withContext(Dispatchers.IO) {
    suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        continuation.resumeWith(runCatching { scanDocuments(signal) })
    }
}

private fun Context.scanDocuments(signal: CancellationSignal): DocumentSearchResult {
    val files = mutableListOf<SearchItem>()
    val folders = mutableListOf<SearchFolder>()
    var partial = false
    val grants = contentResolver.persistedUriPermissions.filter {
        it.isReadPermission && it.uri.scheme == ContentResolver.SCHEME_CONTENT
    }
    grants.forEach { permission ->
        signal.throwIfCanceled()
        val uri = permission.uri
        val tree = DocumentsContract.isTreeUri(uri)
        val authority = uri.authority ?: return@forEach
        val provider = packageManager.resolveContentProvider(authority, 0)?.applicationInfo
            ?.loadLabel(packageManager)?.toString() ?: "Files"
        val pending = ArrayDeque<Pair<String, String>>()
        val visited = mutableSetOf<String>()
        // Even an offline or moved folder must remain removable in the Sources sheet.
        var root = provider
        fun read(target: Uri, parent: String, isRoot: Boolean = false) {
            signal.throwIfCanceled()
            try {
                val cursor = contentResolver.query(target, columns, null, null, null, signal)
                    ?: throw IOException("Folder unavailable")
                cursor.use {
                    if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                        it.extras.containsKey(DocumentsContract.EXTRA_ERROR)) partial = true
                    val idColumn = it.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
                    val nameColumn = it.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
                    val mimeColumn = it.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
                    val sizeColumn = it.getColumnIndex(Document.COLUMN_SIZE)
                    val modifiedColumn = it.getColumnIndex(Document.COLUMN_LAST_MODIFIED)
                    while (it.moveToNext()) {
                        signal.throwIfCanceled()
                        val id = it.getString(idColumn) ?: continue
                        val name = FileRules.name(it.getString(nameColumn).orEmpty())
                        if (isRoot) {
                            root = "$provider · $name"
                            break
                        }
                        if (!visited.add(id)) continue
                        val mime = it.getString(mimeColumn)
                        if (mime == Document.MIME_TYPE_DIR) {
                            if (tree) pending.add(id to name)
                            continue
                        }
                        val child = if (tree) DocumentsContract.buildDocumentUriUsingTree(uri, id) else uri
                        files += SearchItem(
                            id = DocumentsContract.buildDocumentUri(authority, id).toString(),
                            name = name, mime = FileRules.mime(mime),
                            size = if (sizeColumn >= 0 && !it.isNull(sizeColumn)) it.getLong(sizeColumn) else -1L,
                            time = if (modifiedColumn >= 0 && !it.isNull(modifiedColumn)) it.getLong(modifiedColumn) else 0L,
                            source = parent, document = child.toString(), device = true,
                            tree = if (tree) uri.toString() else null,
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
        if (tree) {
            val rootId = DocumentsContract.getTreeDocumentId(uri)
            read(DocumentsContract.buildDocumentUriUsingTree(uri, rootId), provider, isRoot = true)
            folders.add(SearchFolder(uri.toString(), root))
            visited.add(rootId)
            pending.add(rootId to root)
            while (pending.isNotEmpty()) {
                val (id, name) = pending.removeFirst()
                read(DocumentsContract.buildChildDocumentsUriUsingTree(uri, id), name)
            }
        } else read(uri, provider)
    }
    return DocumentSearchResult(files, folders, partial)
}
