package app.quantashare.android.util

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

const val MAX_SAFE_BYTES = 9_007_199_254_740_991L
const val DOWNLOAD_RANGE_BYTES = 8 * 1024 * 1024
const val ENCRYPTED_RECORD_BYTES = 1024 * 1024

object FileRules {
    fun name(input: String): String {
        val basename = input.substringAfterLast('/').substringAfterLast('\\')
        val clean = Normalizer.normalize(basename, Normalizer.Form.NFC)
            .filterNot { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }
            .trim().take(220).trimEnd { it.isHighSurrogate() }
        return clean.takeUnless { it.isEmpty() || it == "." || it == ".." } ?: "Shared file"
    }
    fun mime(input: String?): String = input?.lowercase(Locale.ROOT)
        ?.takeIf { it.length <= 200 && Regex("[a-z0-9!#$&^_.+\\-]+/[a-z0-9!#$&^_.+\\-]+").matches(it) }
        ?: "application/octet-stream"
    fun size(bytes: Long): String {
        if (bytes < 0) return "Checking size"
        if (bytes < 1024) return "$bytes B"
        val exponent = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(1, 5)
        return String.format(Locale.getDefault(), "%.1f %s", bytes / 1024.0.pow(exponent), arrayOf("KB", "MB", "GB", "TB", "PB")[exponent - 1])
    }
    fun parts(size: Long, partSize: Long): Long {
        require(size in 0..MAX_SAFE_BYTES && partSize > 0)
        return size / partSize + if (size % partSize == 0L) 0 else 1
    }
    fun kind(name: String, mime: String): String {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            mime.startsWith("image/") || extension in setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "heic", "svg") -> "Image"
            mime.startsWith("video/") || extension in setOf("mp4", "mkv", "mov", "webm", "avi") -> "Video"
            mime.startsWith("audio/") || extension in setOf("mp3", "wav", "flac", "m4a", "ogg", "opus") -> "Audio"
            mime.startsWith("text/") || extension in setOf("pdf", "doc", "docx", "txt", "xlsx", "csv", "pptx", "epub", "md") -> "Document"
            else -> "File"
        }
    }
}
