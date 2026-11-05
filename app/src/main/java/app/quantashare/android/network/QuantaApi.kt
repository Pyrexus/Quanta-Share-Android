package app.quantashare.android.network

import app.quantashare.android.util.FileRules
import app.quantashare.android.util.MAX_SAFE_BYTES
import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink

@Serializable data class PublicConfig(
    val enabled: Boolean,
    val part_size: Long,
    val public_origin: String,
    val abuse_email: String? = null,
)
@Serializable data class UploadSession(val id: String, val upload_token: String, val part_size: Long, val total_parts: Long)
@Serializable data class UploadedPart(val part_number: Long, val status: String)
@Serializable data class UploadState(
    val id: String,
    val state: String,
    val parts: List<UploadedPart>,
    val next_cursor: String? = null,
    val part_size: Long,
    val total_parts: Long,
    val expires_at: Long,
    val finalization_error: String? = null,
)
@Serializable data class RemoteFile(val id: String, val name: String, val size: Long, val mime: String)
@Serializable data class RemoteShare(val token: String, val url: String, val download_url: String)
@Serializable data class PublishedFile(val file: RemoteFile, val share: RemoteShare)
@Serializable data class SharedFile(val name: String, val size: Long, val mime: String, val created_at: Long, val download_url: String)
@Serializable private data class PartReceipt(val part_number: Long, val size: Long)
data class DownloadMetadata(val size: Long, val etag: String, val sha256: String)
sealed interface Completion {
    data class Pending(val retryAfterSeconds: Long) : Completion
    data class Published(val value: PublishedFile) : Completion
}

class ApiException(val code: String, val status: Int, val retryAfterSeconds: Long = 0) : IOException(friendlyError(code, status)) {
    val retryable: Boolean get() = status in setOf(408, 425, 429, 500, 502, 503, 504) || code in setOf("PART_BUSY", "FINALIZATION_BUSY", "ACCOUNT_COOLDOWN")
}
class ProtocolException(message: String = "The server response could not be verified. Try again.") : IOException(message)

fun friendlyError(code: String, status: Int = 0): String = when {
    code == "CONTENT_BLOCKED" || status == 451 -> "This file is unavailable under our content policy."
    code in setOf("UPLOAD_EXPIRED", "UPLOAD_CANCELLED") -> "This unfinished upload has expired. Resume to start a new transfer."
    code in setOf("PART_BUSY", "FINALIZATION_BUSY", "ACCOUNT_COOLDOWN") -> "The transfer is still being processed. Wait a moment, then resume."
    status == 429 -> "Too many requests. Please wait a moment before trying again."
    code == "UPLOADS_UNAVAILABLE" || status == 503 -> "Sharing is temporarily unavailable. Your local file is safe; try again later."
    status == 404 || status == 410 -> "This link is unavailable. It may have been removed."
    status == 401 || status == 403 -> "This transfer is no longer authorized. Start a new upload or check the link."
    code in setOf("HASH_MISMATCH", "PART_CONFLICT") -> "File verification failed. The transfer was stopped to protect your data."
    else -> "The transfer could not finish. Please try again."
}

/** Fixed-origin HTTPS only. No cookies, logging, redirects, or application/admin keys. */
class QuantaApi(val urls: UrlPolicy, client: OkHttpClient? = null) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = (client ?: OkHttpClient()).newBuilder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS)
        .cache(null)
        .addInterceptor { chain ->
            if (!urls.owns(chain.request().url)) throw IOException("Connection to an untrusted server was blocked.")
            chain.proceed(chain.request())
        }.build()
    private val mediaJson = "application/json; charset=utf-8".toMediaType()
    private fun request(vararg segments: String): Request.Builder = Request.Builder()
        .url(urls.endpoint(*segments)).header("Accept", "application/json").header("Accept-Encoding", "identity")
        .header("User-Agent", "QuantaShare-Android/1.0")
    private fun uploadRequest(id: String, token: String, vararg suffix: String): Request.Builder =
        request("v1", "public", "uploads", urls.uploadId(id), *suffix).header("Authorization", "Bearer ${urls.token(token)}")

    private suspend fun <T> execute(request: Request, read: (Response) -> T): T = suspendCancellableCoroutine { result ->
        val call = client.newCall(request)
        result.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (result.isActive) result.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        if (!result.isActive) return
                        if (!response.isSuccessful) throw apiError(response)
                        val value = read(response)
                        if (result.isActive) result.resume(value)
                    } catch (error: Exception) { if (result.isActive) result.resumeWithException(error) }
                }
            }
        })
    }
    private fun boundedBody(response: Response): String {
        val body = response.body ?: throw ProtocolException()
        if (body.contentLength() > 256 * 1024) throw ProtocolException()
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        body.byteStream().use { source ->
            while (output.size() <= 256 * 1024) {
                val count = source.read(buffer, 0, minOf(buffer.size, 256 * 1024 + 1 - output.size()))
                if (count < 0) break
                if (count > 0) output.write(buffer, 0, count)
            }
        }
        val bytes = output.toByteArray()
        try { if (bytes.size > 256 * 1024) throw ProtocolException(); return bytes.toString(Charsets.UTF_8) }
        finally { bytes.fill(0) }
    }
    private fun data(response: Response): JsonObject = try {
        json.parseToJsonElement(boundedBody(response)).jsonObject["data"]?.jsonObject ?: throw ProtocolException()
    } catch (_: Exception) { throw ProtocolException() }
    private fun apiError(response: Response): ApiException {
        val code = runCatching {
            json.parseToJsonElement(boundedBody(response)).jsonObject["error"]?.jsonObject?.get("code")?.jsonPrimitive?.content
        }.getOrNull()?.takeIf { Regex("[A-Z0-9_]{1,80}").matches(it) } ?: "REQUEST_FAILED"
        // Raw provider messages and URLs are deliberately never surfaced to app users.
        return ApiException(code, response.code, response.header("Retry-After")?.toLongOrNull()?.coerceIn(0, 3600) ?: 0)
    }
    private inline fun <reified T> decode(response: Response): T = try {
        json.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), data(response))
    } catch (_: Exception) { throw ProtocolException() }

    suspend fun config(): PublicConfig = execute(request("v1", "public", "config").build()) {
        decode<PublicConfig>(it).also { config ->
            if (config.part_size !in 1..50L * 1024 * 1024) throw ProtocolException()
        }
    }
    @Serializable private data class NewUpload(val name: String, val size: Long, val mime: String)
    /** Initialization is not automatically retried: a lost response has an unknown capability. */
    suspend fun initialize(name: String, size: Long, mime: String): UploadSession {
        require(size in 0..MAX_SAFE_BYTES)
        val body = json.encodeToString(NewUpload(FileRules.name(name), size, FileRules.mime(mime))).toRequestBody(mediaJson)
        return execute(request("v1", "public", "uploads").post(body).build()) {
            decode<UploadSession>(it).also { value ->
                try { urls.uploadId(value.id); urls.token(value.upload_token) } catch (_: IllegalArgumentException) { throw ProtocolException() }
                if (value.part_size !in 1..50L * 1024 * 1024 || value.total_parts != FileRules.parts(size, value.part_size)) throw ProtocolException()
            }
        }
    }
    suspend fun uploadState(id: String, token: String, cursor: String? = null): UploadState {
        val builder = uploadRequest(id, token)
        if (cursor != null) {
            require(cursor.toLongOrNull()?.let { it >= 0 } == true)
            builder.url(urls.endpoint("v1", "public", "uploads", id).newBuilder().addQueryParameter("cursor", cursor).build())
        }
        return execute(builder.build()) { decode<UploadState>(it).also { state ->
            if (state.id != id || state.part_size !in 1..50L * 1024 * 1024 || state.total_parts !in 0..MAX_SAFE_BYTES ||
                state.parts.size > 1000 || state.parts.any { part -> part.part_number !in 0 until state.total_parts } ||
                state.next_cursor?.let { next -> next.toLongOrNull()?.let { n -> n > (cursor?.toLongOrNull() ?: -1) } != true } == true) throw ProtocolException()
        } }
    }
    suspend fun putPart(id: String, token: String, number: Long, size: Long, sha256: String, input: () -> InputStream, progress: (Long) -> Unit) {
        require(number >= 0 && size in 1..50L * 1024 * 1024 && Regex("[a-f0-9]{64}").matches(sha256))
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                val buffer = ByteArray(64 * 1024)
                try {
                    input().use { stream ->
                        var sent = 0L
                        while (sent < size) {
                            val count = stream.read(buffer, 0, minOf(buffer.size.toLong(), size - sent).toInt())
                            if (count < 0) throw IOException("The private file copy is incomplete.")
                            if (count == 0) continue
                            sink.write(buffer, 0, count); sent += count; progress(sent)
                        }
                    }
                } finally { buffer.fill(0) }
            }
        }
        execute(uploadRequest(id, token, "parts", number.toString()).header("X-Part-SHA256", sha256).put(body).build()) {
            val receipt = decode<PartReceipt>(it)
            if (receipt.part_number != number || receipt.size != size) throw ProtocolException()
        }
    }
    suspend fun complete(id: String, token: String, retryVerification: Boolean = false): Completion {
        val builder = uploadRequest(id, token, "complete").post(ByteArray(0).toRequestBody(mediaJson))
        if (retryVerification) builder.url(urls.endpoint("v1", "public", "uploads", id, "complete").newBuilder().addQueryParameter("retry", "1").build())
        return execute(builder.build()) { response ->
            if (response.code == 202) {
                val value = data(response)
                if (value["state"]?.jsonPrimitive?.content != "finalizing") throw ProtocolException()
                Completion.Pending(value["retry_after"]?.jsonPrimitive?.content?.toLongOrNull()?.coerceIn(1, 30) ?: 2)
            } else {
                val value = decode<PublishedFile>(response)
                if (value.file.size !in 0..MAX_SAFE_BYTES || urls.parseShare(value.share.url) != value.share.token ||
                    value.share.download_url != urls.downloadUrl(value.share.token).toString()) throw ProtocolException()
                Completion.Published(value)
            }
        }
    }
    suspend fun abort(id: String, token: String) { execute(uploadRequest(id, token).delete().build()) { Unit } }
    suspend fun share(token: String): SharedFile = execute(request("v1", "public", "shares", urls.token(token)).build()) {
        decode<SharedFile>(it).also { file ->
            if (file.size !in 0..MAX_SAFE_BYTES || file.download_url != urls.downloadUrl(token).toString()) throw ProtocolException()
        }
    }
    suspend fun head(token: String): DownloadMetadata = execute(Request.Builder().url(urls.downloadUrl(token))
        .header("Accept-Encoding", "identity").head().build()) {
        val size = it.header("Content-Length")?.toLongOrNull()
        val etag = it.header("ETag")
        val match = etag?.let { value -> Regex("\"([a-f0-9]{64})-[0-9]+\"").matchEntire(value) }
        if (size == null || size !in 0..MAX_SAFE_BYTES || match == null || it.header("Accept-Ranges") != "bytes") throw ProtocolException()
        DownloadMetadata(size, etag, match.groupValues[1])
    }
    suspend fun range(token: String, metadata: DownloadMetadata, start: Long, end: Long): ByteArray {
        require(start >= 0 && end >= start && end < metadata.size && end - start < 8L * 1024 * 1024)
        val request = Request.Builder().url(urls.downloadUrl(token)).header("Range", "bytes=$start-$end")
            .header("If-Range", metadata.etag).header("Accept-Encoding", "identity").build()
        return execute(request) { response ->
            val length = end - start + 1
            // Streaming HTTP responses may omit Content-Length. Content-Range plus the
            // bounded read below still verifies the exact number of delivered bytes.
            val declaredLength = response.header("Content-Length")
            if (response.code != 206 || response.header("ETag") != metadata.etag ||
                response.header("Content-Range") != "bytes $start-$end/${metadata.size}" ||
                declaredLength != null && declaredLength.toLongOrNull() != length ||
                response.header("Content-Encoding")?.let { it != "identity" } == true) throw ProtocolException("The downloaded file changed. Restart the download.")
            val bytes = ByteArray(length.toInt())
            try {
                val stream = response.body?.byteStream() ?: throw ProtocolException()
                var position = 0
                while (position < bytes.size) {
                    val count = stream.read(bytes, position, bytes.size - position)
                    if (count < 0) throw IOException("The download was interrupted. Resume to try again.")
                    if (count > 0) position += count
                }
                if (stream.read() != -1) throw ProtocolException()
                bytes
            } catch (error: Exception) { bytes.fill(0); throw error }
        }
    }
}

/** Only replay-safe operations opt into a bounded retry; long cooldowns stay visible to the user. */
suspend fun <T> replaySafe(block: suspend () -> T): T {
    var attempt = 0
    while (true) {
        try { return block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: IOException) {
            if (error is ProtocolException || (error is ApiException && (!error.retryable || error.retryAfterSeconds > 15)) || attempt >= 2) throw error
            val seconds = maxOf(1L shl attempt, (error as? ApiException)?.retryAfterSeconds ?: 0)
            attempt++; delay(seconds * 1000)
        }
    }
}
