package app.quantashare.android.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Capability URLs can never choose a server or redirect credentials to another origin. */
class UrlPolicy(origin: String, webOrigin: String = origin) {
    private fun validatedOrigin(value: String): HttpUrl = value.toHttpUrl().also {
        require(it.isHttps && it.username.isEmpty() && it.password.isEmpty())
        require(it.encodedPath == "/" && it.query == null && it.fragment == null)
    }
    val origin: HttpUrl = validatedOrigin(origin)
    val webOrigin: HttpUrl = validatedOrigin(webOrigin)
    private fun matchesOrigin(url: HttpUrl, trusted: HttpUrl): Boolean = url.isHttps && url.host == trusted.host && url.port == trusted.port &&
        url.username.isEmpty() && url.password.isEmpty()
    fun owns(url: HttpUrl): Boolean = matchesOrigin(url, origin)
    /** Android's native media stack follows cross-domain redirects by default.
     * Keep preview authorization scoped even when a redirect reaches a player. */
    fun mediaHeaders(source: String, ownerToken: String? = null): Map<String, String> {
        require(owns(source.toHttpUrl())) { "Untrusted media source" }
        return buildMap {
            put("android-allow-cross-domain-redirect", "0")
            put("Accept-Encoding", "identity")
            ownerToken?.let { put("Authorization", "Bearer ${profileToken(it)}") }
        }
    }
    fun endpoint(vararg segments: String): HttpUrl = origin.newBuilder().apply {
        segments.forEach { addPathSegment(it) }
    }.build()
    fun webEndpoint(vararg segments: String): HttpUrl = webOrigin.newBuilder().apply {
        segments.forEach { addPathSegment(it) }
    }.build()
    fun uploadId(id: String): String = id.also {
        require(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}").matches(it)) { "Invalid upload identifier" }
    }
    fun token(token: String): String = token.also {
        require(Regex("(?:[A-Za-z0-9]{8}|[A-Za-z0-9_-]{43}|[A-Za-z0-9_-]{22})").matches(it)) { "Invalid share capability" }
    }
    fun profileToken(value: String): String = value.also { require(Regex("[A-Za-z0-9_-]{43}").matches(it)) }
    fun shareUrl(token: String): String = webEndpoint("s", token(token)).toString()
    fun collectionUrl(token: String): String = webEndpoint("c", token(token)).toString()
    fun downloadUrl(token: String): HttpUrl = webEndpoint("s", token(token), "download")
    fun previewUrl(token: String): HttpUrl = webEndpoint("s", token(token), "preview")
    fun apiDownloadUrl(token: String): HttpUrl = endpoint("s", token(token), "download")
    fun apiPreviewUrl(token: String): HttpUrl = endpoint("s", token(token), "preview")
    fun cloudContentUrl(fileId: String, preview: Boolean = false): HttpUrl = endpoint("v1", "public", "cloud", "files", uploadId(fileId), if (preview) "preview" else "download")
    fun parseCollection(input: String): String? = parse(input, allowDownload = false, collection = true)
    fun isShareLink(input: String): Boolean = parseShare(input) != null || parseCollection(input) != null
    fun parseShare(input: String): String? = parse(input, allowDownload = false)
    /** Android also routes the exact download URL to us; always show its canonical share page. */
    fun normalizeIncomingShare(input: String): String? = parse(input, allowDownload = true)?.let(::shareUrl) ?: parseCollection(input)?.let(::collectionUrl)
    private fun parse(input: String, allowDownload: Boolean, collection: Boolean = false): String? = runCatching {
        if (input.length > 2048) return null
        val url = input.trim().toHttpUrl()
        val legacy = webOrigin.host == "quanta-share.100coldice.workers.dev" && webOrigin.port == 443 &&
            url.isHttps && url.host == "tgstore.100coldice.workers.dev" && url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
        if ((!owns(url) && !matchesOrigin(url, webOrigin) && !legacy) || url.query != null || url.fragment != null) return null
        val parts = url.pathSegments
        val prefix = if (collection) "c" else "s"
        if (parts.size !in 2..3 || parts[0] != prefix) return null
        val suffix = if (parts.size == 3 && allowDownload && parts[2] == "download") "/download" else ""
        if (parts.size == 3 && suffix.isEmpty() || url.encodedPath != "/$prefix/${parts[1]}$suffix") return null
        token(parts[1])
    }.getOrNull()
}
