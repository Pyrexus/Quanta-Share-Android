package app.quantashare.android.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Capability URLs can never choose a server or redirect credentials to another origin. */
class UrlPolicy(origin: String) {
    val origin: HttpUrl = origin.toHttpUrl().also {
        require(it.isHttps && it.username.isEmpty() && it.password.isEmpty())
        require(it.encodedPath == "/" && it.query == null && it.fragment == null)
    }
    fun owns(url: HttpUrl): Boolean = url.isHttps && url.host == origin.host && url.port == origin.port &&
        url.username.isEmpty() && url.password.isEmpty()
    fun endpoint(vararg segments: String): HttpUrl = origin.newBuilder().apply {
        segments.forEach { addPathSegment(it) }
    }.build()
    fun uploadId(id: String): String = id.also {
        require(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}").matches(it)) { "Invalid upload identifier" }
    }
    fun token(token: String): String = token.also {
        require(Regex("[A-Za-z0-9_-]{43}").matches(it)) { "Invalid share capability" }
    }
    fun shareUrl(token: String): String = endpoint("s", token(token)).toString()
    fun downloadUrl(token: String): HttpUrl = endpoint("s", token(token), "download")
    fun parseShare(input: String): String? = parse(input, allowDownload = false)
    /** Android also routes the exact download URL to us; always show its canonical share page. */
    fun normalizeIncomingShare(input: String): String? = parse(input, allowDownload = true)?.let(::shareUrl)
    private fun parse(input: String, allowDownload: Boolean): String? = runCatching {
        if (input.length > 2048) return null
        val url = input.trim().toHttpUrl()
        if (!owns(url) || url.query != null || url.fragment != null) return null
        val parts = url.pathSegments
        if (parts.size !in 2..3 || parts[0] != "s") return null
        val suffix = if (parts.size == 3 && allowDownload && parts[2] == "download") "/download" else ""
        if (parts.size == 3 && suffix.isEmpty() || url.encodedPath != "/s/${parts[1]}$suffix") return null
        token(parts[1])
    }.getOrNull()
}
