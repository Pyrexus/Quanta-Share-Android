package app.quantashare.android.transfer

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.InputStream
import java.io.OutputStream

interface ContentAccess {
    fun source(uri: String): InputStream
    fun destination(uri: String): OutputStream
    fun releaseSource(uri: String) {}
    fun deleteDestination(uri: String): Boolean = false
}

class AndroidContentAccess(private val resolver: ContentResolver) : ContentAccess {
    private fun content(uri: String): Uri = Uri.parse(uri).also { require(it.scheme == "content") { "Choose a file with Android's file picker." } }
    override fun source(uri: String): InputStream = resolver.openInputStream(content(uri)) ?: throw TransferFailure("SOURCE_UNAVAILABLE", "The selected file is no longer available. Choose it again.")
    override fun destination(uri: String): OutputStream = resolver.openOutputStream(content(uri), "wt") ?: throw TransferFailure("SAVE_FAILED", "Choose another location to save this file.")
    override fun releaseSource(uri: String) {
        runCatching { resolver.releasePersistableUriPermission(content(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    override fun deleteDestination(uri: String): Boolean = runCatching { DocumentsContract.deleteDocument(resolver, content(uri)) }.getOrDefault(false)
}
