package app.quantashare.android.network

import app.quantashare.android.util.FileRules
import app.quantashare.android.util.MAX_SAFE_BYTES
import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import okhttp3.CookieJar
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
@Serializable data class UploadSession(val id: String, val upload_token: String, val part_size: Long, val total_parts: Long, val upload_transport: String? = null)
@Serializable data class UploadedPart(val part_number: Long, val status: String, val size: Long? = null, val hash: String? = null)
@Serializable data class UploadState(
    val id: String,
    val state: String,
    val parts: List<UploadedPart>,
    val next_cursor: String? = null,
    val part_size: Long,
    val total_parts: Long,
    val expires_at: Long,
    val finalization_error: String? = null,
    val upload_transport: String? = null,
)
@Serializable data class RemoteFile(val id: String, val name: String, val size: Long, val mime: String, val sha256: String? = null)
@Serializable data class RemoteShare(val token: String, val url: String, val download_url: String, val short_url: String? = null, val preview_url: String? = null, val expires_at: Long? = null, val one_time: Boolean = false)
@Serializable data class PublishedFile(val file: RemoteFile, val share: RemoteShare)
@Serializable data class SharedFile(val name: String, val size: Long, val mime: String, val created_at: Long, val download_url: String, val sender_name: String? = null, val preview_url: String? = null, val expires_at: Long? = null, val one_time: Boolean = false, val cloud_file_id: String? = null)
@Serializable data class DownloadSession(val session_token: String, val download_url: String, val expires_at: Long)
data class CloudAccess(val fileId: String, val profileToken: String)
@Serializable data class RemoteProfile(val id: String, val name: String, val created_at: Long, val photo_url: String? = null, val firebase_uid: String? = null)
@Serializable data class CreatedProfile(val token: String, val profile: RemoteProfile, val expires_at: Long = 0)
@Serializable data class CloudFile(val id: String, val name: String, val size: Long, val mime: String, val category: String, val folder_id: String? = null, val created_at: Long, val share: RemoteShare, val download_url: String? = null, val preview_url: String? = null)
@Serializable data class CloudFolder(val id: String, val name: String, val parent_id: String? = null, val created_at: Long)
@Serializable data class CategoryStats(val category: String, val files: Long, val bytes: Long)
@Serializable data class CloudStats(val total_files: Long = 0, val total_bytes: Long = 0, val categories: List<CategoryStats> = emptyList())
@Serializable data class CloudListing(val files: List<CloudFile> = emptyList(), val folders: List<CloudFolder> = emptyList(), val stats: CloudStats = CloudStats(), val next_cursor: String? = null)
@Serializable data class CollectionFile(val id: String = "", val name: String, val size: Long, val mime: String, val created_at: Long = 0, val share: RemoteShare)
@Serializable data class SharedCollection(val token: String, val url: String, val short_url: String? = null, val name: String, val sender_name: String? = null, val files: List<CollectionFile>)
@Serializable data class UploadCapability(val upload_id: String, val upload_token: String)
@Serializable private data class PartReceipt(val part_number: Long, val size: Long, val hash: String? = null)
data class DownloadMetadata(val size: Long, val etag: String, val sha256: String)
sealed interface Completion {
    data class Pending(val retryAfterSeconds: Long) : Completion
    data class Published(val value: PublishedFile) : Completion
}

class ApiException(val code: String, val status: Int, val retryAfterSeconds: Long = 0) : IOException(friendlyError(code, status)) {
    val retryable: Boolean get() = code !in setOf("HASH_MISMATCH", "PART_CONFLICT", "OPERATION_CONFLICT", "CONTENT_BLOCKED") &&
        (status in setOf(408, 425, 429, 500, 502, 503, 504) || code in setOf("PART_BUSY", "FINALIZATION_BUSY", "ACCOUNT_COOLDOWN", "OPERATION_BUSY", "UPLOAD_BUSY"))
}
class ProtocolException(message: String = "The server response could not be verified. Try again.") : IOException(message)

fun friendlyError(code: String, status: Int = 0): String = when {
    code == "SHARE_EXHAUSTED" -> "This one-time link has already been used or its download session ended. Ask the sender for a new link."
    code == "SHARE_EXPIRED" -> "This share link has expired. Ask the sender for a new link."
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

data class ApiTimeouts(val metadataCallMillis: Long = 120_000, val uploadIdleMillis: Long = 30_000, val uploadReceiptMillis: Long = 120_000,
    val streamHandshakeMillis: Long = 30_000, val streamProgressMillis: Long = 300_000, val downloadIdleMillis: Long = 90_000) {
    init { require(metadataCallMillis > 0 && uploadIdleMillis > 0 && uploadReceiptMillis > 0 && streamHandshakeMillis > 0 && streamProgressMillis > 0 && downloadIdleMillis > 0) }
}

/** Fixed-origin HTTPS only. No cookies, logging, redirects, or application/admin keys. */
class QuantaApi(val urls: UrlPolicy, client: OkHttpClient? = null, private val timeouts: ApiTimeouts = ApiTimeouts()) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = (client ?: OkHttpClient()).newBuilder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS).callTimeout(timeouts.metadataCallMillis, TimeUnit.MILLISECONDS)
        .cache(null)
        .addInterceptor { chain ->
            if (!urls.owns(chain.request().url)) throw IOException("Connection to an untrusted server was blocked.")
            chain.proceed(chain.request())
        }.build()
    // A progressing upload must not be killed by the metadata client's two-minute
    // whole-call deadline. Bound a stalled socket instead, and give the server a
    // separate window to commit a part after its last byte has been sent.
    private val uploadClient = this.client.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(timeouts.uploadIdleMillis, TimeUnit.MILLISECONDS).readTimeout(timeouts.uploadReceiptMillis, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS).build()
    // Size-bounded downloads may make steady progress for longer than a metadata
    // request. Bound the time between incoming bytes, not the whole response.
    private val downloadClient = this.client.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(timeouts.downloadIdleMillis, TimeUnit.MILLISECONDS).build()
    private val mediaJson = "application/json; charset=utf-8".toMediaType()
    private fun request(vararg segments: String): Request.Builder = Request.Builder()
        .url(urls.endpoint(*segments)).header("Accept", "application/json").header("Accept-Encoding", "identity")
        .header("User-Agent", "QuantaShare-Android/1.0")
    private fun uploadRequest(id: String, token: String, vararg suffix: String): Request.Builder =
        request("v1", "public", "uploads", urls.uploadId(id), *suffix).header("Authorization", "Bearer ${urls.token(token)}")

    private suspend fun <T> execute(request: Request, transport: OkHttpClient = client, read: (Response) -> T): T = suspendCancellableCoroutine { result ->
        val call = transport.newCall(request)
        result.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (result.isActive) result.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    try {
                        if (!result.isActive) return
                        if (!response.isSuccessful) throw apiError(response)
                        val value = read(response)
                        if (result.isActive) result.resume(value) else if (value is ByteArray) value.fill(0)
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
    private fun data(response: Response): JsonObject {
        // Preserve transport failures so interrupted receipts can be reconciled.
        val body = boundedBody(response)
        return try { json.parseToJsonElement(body).jsonObject["data"]?.jsonObject ?: throw ProtocolException() }
        catch (_: Exception) { throw ProtocolException() }
    }
    private fun apiError(response: Response): ApiException {
        val code = runCatching {
            json.parseToJsonElement(boundedBody(response)).jsonObject["error"]?.jsonObject?.get("code")?.jsonPrimitive?.content
        }.getOrNull()?.takeIf { Regex("[A-Z0-9_]{1,80}").matches(it) } ?: "REQUEST_FAILED"
        // Raw provider messages and URLs are deliberately never surfaced to app users.
        return ApiException(code, response.code, response.header("Retry-After")?.toLongOrNull()?.coerceIn(0, 3600) ?: 0)
    }
    private inline fun <reified T> decode(response: Response): T = try {
        json.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), data(response))
    } catch (error: IOException) { throw error }
    catch (_: Exception) { throw ProtocolException() }

    suspend fun config(): PublicConfig = execute(request("v1", "public", "config").build()) {
        decode<PublicConfig>(it).also { config ->
            if (config.part_size !in 1..50L * 1024 * 1024) throw ProtocolException()
        }
    }
    @Serializable private data class NewUpload(val name: String, val size: Long, val mime: String, val profile_token: String? = null, val anonymous: Boolean = true, val expires_in: Long? = null, val one_time: Boolean = false)
    /** Initialization is not automatically retried: a lost response has an unknown capability. */
    suspend fun initialize(name: String, size: Long, mime: String, profileToken: String? = null, anonymous: Boolean = true, expiresIn: Long? = null, oneTime: Boolean = false): UploadSession {
        require(size in 0..MAX_SAFE_BYTES)
        require(expiresIn == null || expiresIn in 60..31_536_000)
        val body = json.encodeToString(NewUpload(FileRules.name(name), size, FileRules.mime(mime), profileToken?.let(urls::profileToken), anonymous, expiresIn, oneTime)).toRequestBody(mediaJson)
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
                state.parts.size > 1000 || state.parts.map { it.part_number }.distinct().size != state.parts.size ||
                state.parts.any { part -> part.part_number !in 0 until state.total_parts || part.status !in setOf("writing", "ready", "failed") ||
                    part.size?.let { it !in 1..state.part_size } == true || part.hash?.let { !Regex("[a-f0-9]{64}").matches(it) } == true } ||
                state.next_cursor?.let { next -> next.toLongOrNull()?.let { n -> n > (cursor?.toLongOrNull() ?: -1) } != true } == true) throw ProtocolException()
        } }
    }
    suspend fun putPart(id: String, token: String, number: Long, size: Long, sha256: String, input: () -> InputStream, progress: (Long) -> Unit) {
        putPart(id, token, number, size, sha256, input, progress, {})
    }
    suspend fun streamUpload(id: String, token: String, size: Long, partSize: Long, input: suspend (Long) -> InputStream,
        progress: (Long) -> Unit, checkpoint: suspend (Long) -> Unit) {
        require(size in 0..MAX_SAFE_BYTES && partSize in 1..8L * 1024 * 1024)
        val connection = request("v1", "public", "uploads", urls.uploadId(id), "stream")
            .header("Origin", urls.origin.toString().removeSuffix("/"))
            .header("Sec-WebSocket-Protocol", "${UploadSocketTransport.PROTOCOL}, bearer.${urls.token(token)}").build()
        UploadSocketTransport(uploadClient, timeouts.streamHandshakeMillis, timeouts.streamProgressMillis).send(connection, size, partSize, input, progress, checkpoint, ::apiError)
    }
    internal suspend fun putPart(id: String, token: String, number: Long, size: Long, sha256: String, input: () -> InputStream, progress: (Long) -> Unit, bodySent: () -> Unit) = coroutineScope {
        require(number >= 0 && size in 1..50L * 1024 * 1024 && Regex("[a-f0-9]{64}").matches(sha256))
        val requestBodySent = CompletableDeferred<Unit>()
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
                        sink.flush()
                        requestBodySent.complete(Unit)
                        bodySent()
                    }
                } finally { buffer.fill(0) }
            }
        }
        val receiptDeadline = launch {
            requestBodySent.await()
            delay(timeouts.uploadReceiptMillis)
            throw SocketTimeoutException("The server has not confirmed this upload part yet.")
        }
        try {
            execute(uploadRequest(id, token, "parts", number.toString()).header("X-Part-SHA256", sha256).put(body).build(), uploadClient) {
                val receipt = decode<PartReceipt>(it)
                if (receipt.part_number != number || receipt.size != size || receipt.hash?.let { hash -> hash != sha256 } == true) throw ProtocolException()
            }
        } finally { receiptDeadline.cancelAndJoin() }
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
                validateShare(value.share)
                if (value.file.sha256?.let { !Regex("[a-f0-9]{64}").matches(it) } == true) throw ProtocolException()
                if (value.file.size !in 0..MAX_SAFE_BYTES || urls.parseShare(value.share.url) != value.share.token ||
                    value.share.download_url != urls.downloadUrl(value.share.token).toString()) throw ProtocolException()
                Completion.Published(value)
            }
        }
    }
    suspend fun abort(id: String, token: String) { execute(uploadRequest(id, token).delete().build()) { Unit } }
    suspend fun createProfile(): CreatedProfile = execute(request("v1", "public", "profiles").post("{}".toRequestBody(mediaJson)).build()) {
        decode<CreatedProfile>(it).also { value -> urls.profileToken(value.token) }
    }
    @Serializable private data class FirebaseLogin(val id_token: String, val legacy_token: String? = null)
    suspend fun firebaseAuth(idToken: String, legacyToken: String? = null): CreatedProfile = execute(request("v1", "public", "auth", "firebase")
        .post(json.encodeToString(FirebaseLogin(idToken, legacyToken)).toRequestBody(mediaJson)).build()) {
        decode<CreatedProfile>(it).also { value -> urls.profileToken(value.token) }
    }
    suspend fun firebaseLogout(token: String) { execute(profileRequest(token, "auth", "logout").post("{}".toRequestBody(mediaJson)).build()) { Unit } }
    private fun profileRequest(token: String, vararg path: String): Request.Builder = request("v1", "public", *path).header("Authorization", "Bearer ${urls.profileToken(token)}")
    suspend fun profile(token: String): RemoteProfile = execute(profileRequest(token, "profile").build()) { decode<RemoteProfile>(it) }
    @Serializable private data class ProfileUpdate(val name: String)
    suspend fun updateProfile(token: String, name: String): RemoteProfile = execute(profileRequest(token, "profile").patch(json.encodeToString(ProfileUpdate(name.trim().take(80))).toRequestBody(mediaJson)).build()) { decode<RemoteProfile>(it) }
    suspend fun cloud(token: String, folderId: String? = null, cursor: String? = null, sort: String = "latest"): CloudListing {
        require(sort in setOf("latest", "oldest", "biggest", "smallest"))
        val url = urls.endpoint("v1", "public", "cloud").newBuilder().addQueryParameter("limit", "100")
            .addQueryParameter("sort", sort)
        folderId?.let { url.addQueryParameter("folder_id", it) }; cursor?.let { url.addQueryParameter("cursor", it) }
        return execute(profileRequest(token, "cloud").url(url.build()).build()) { decode<CloudListing>(it).also { listing ->
            listing.files.forEach(::validateCloudFile)
        } }
    }
    @Serializable private data class SaveCloudFile(val upload_id: String, val upload_token: String, val folder_id: String? = null)
    suspend fun saveCloud(token: String, uploadId: String, uploadToken: String, folderId: String? = null): CloudFile = execute(profileRequest(token, "cloud", "files")
        .post(json.encodeToString(SaveCloudFile(urls.uploadId(uploadId), urls.profileToken(uploadToken), folderId)).toRequestBody(mediaJson)).build()) { decode<CloudFile>(it).also(::validateCloudFile) }
    @Serializable private data class NewFolder(val name: String, val parent_id: String? = null)
    suspend fun createFolder(token: String, name: String, parentId: String? = null): CloudFolder = execute(profileRequest(token, "cloud", "folders")
        .post(json.encodeToString(NewFolder(name.trim().take(120), parentId)).toRequestBody(mediaJson)).build()) { decode<CloudFolder>(it) }
    suspend fun removeCloud(token: String, id: String) { execute(profileRequest(token, "cloud", "files", id).delete().build()) { Unit } }
    @Serializable private data class CloudUpdate(val name: String? = null, val folder_id: String? = null)
    suspend fun renameCloud(token: String, id: String, name: String): CloudFile = execute(profileRequest(token, "cloud", "files", id)
        .patch(json.encodeToString(CloudUpdate(name = FileRules.name(name))).toRequestBody(mediaJson)).build()) { decode<CloudFile>(it).also(::validateCloudFile) }
    suspend fun moveCloud(token: String, id: String, folderId: String?): CloudFile {
        val body = kotlinx.serialization.json.buildJsonObject { put("folder_id", folderId?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull) }
        return execute(profileRequest(token, "cloud", "files", id).patch(body.toString().toRequestBody(mediaJson)).build()) { decode<CloudFile>(it).also(::validateCloudFile) }
    }
    @Serializable private data class NewCollection(val files: List<UploadCapability>, val name: String, val anonymous: Boolean, val request_id: String)
    suspend fun createCollection(token: String, files: List<UploadCapability>, name: String, anonymous: Boolean, requestId: String): SharedCollection = execute(profileRequest(token, "collections")
        .post(json.encodeToString(NewCollection(files, name, anonymous, requestId)).toRequestBody(mediaJson)).build()) { decode<SharedCollection>(it).also(::validateCollection) }
    suspend fun collection(token: String): SharedCollection = execute(request("v1", "public", "collections", urls.token(token)).build()) { decode<SharedCollection>(it).also(::validateCollection) }
    private fun validateShare(share: RemoteShare) {
        if (urls.parseShare(share.url) != share.token || share.download_url != urls.downloadUrl(share.token).toString() ||
            share.short_url?.let { urls.parseShare(it) == null } == true || share.preview_url?.let { it != urls.previewUrl(share.token).toString() } == true) throw ProtocolException()
    }
    private fun validateCloudFile(file: CloudFile) {
        validateShare(file.share)
        if (runCatching { urls.uploadId(file.id) }.isFailure || file.size !in 0..MAX_SAFE_BYTES ||
            file.download_url?.let { it != urls.cloudContentUrl(file.id).toString() } == true ||
            file.preview_url?.let { it != urls.cloudContentUrl(file.id, preview = true).toString() } == true) throw ProtocolException()
    }
    private fun validateCollection(value: SharedCollection) {
        if (urls.parseCollection(value.url) != value.token || value.short_url?.let { urls.parseCollection(it) == null } == true) throw ProtocolException()
        value.files.forEach { validateShare(it.share) }
    }
    suspend fun share(token: String): SharedFile = execute(request("v1", "public", "shares", urls.token(token)).build()) {
        decode<SharedFile>(it).also { file ->
            if (file.size !in 0..MAX_SAFE_BYTES || file.download_url != urls.downloadUrl(token).toString()) throw ProtocolException()
        }
    }
    fun cloudPreviewUrl(fileId: String): String = urls.cloudContentUrl(fileId, preview = true).toString()
    private fun downloadRequest(token: String, sessionToken: String? = null, cloud: CloudAccess? = null, preview: Boolean = false): Request.Builder {
        val builder = Request.Builder().header("Accept-Encoding", "identity")
        if (cloud != null) builder.url(urls.cloudContentUrl(cloud.fileId, preview)).header("Authorization", "Bearer ${urls.profileToken(cloud.profileToken)}")
        else {
            builder.url(if (preview) urls.apiPreviewUrl(token) else urls.apiDownloadUrl(token))
            sessionToken?.let { builder.header("X-Download-Session", urls.profileToken(it)) }
        }
        return builder
    }
    suspend fun downloadSession(token: String, proposedSession: String): DownloadSession = execute(request("v1", "public", "shares", urls.token(token), "download-session")
        .header("X-Download-Session", urls.profileToken(proposedSession)).post("{}".toRequestBody(mediaJson)).build()) {
        decode<DownloadSession>(it).also { session ->
            if (session.session_token != proposedSession || session.download_url != urls.downloadUrl(token).toString() || session.expires_at <= System.currentTimeMillis()) throw ProtocolException()
            try { urls.profileToken(session.session_token) } catch (_: IllegalArgumentException) { throw ProtocolException() }
        }
    }
    suspend fun previewBytes(token: String, maximum: Int = 32 * 1024 * 1024, cloud: CloudAccess? = null): ByteArray = execute(downloadRequest(token, cloud = cloud, preview = true).build(), downloadClient) { response ->
        val body = response.body ?: throw ProtocolException()
        if (body.contentLength() > maximum) throw ProtocolException("Download this file to open the full preview.")
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        try {
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (output.size() + read > maximum) throw ProtocolException("Download this file to open the full preview.")
                    output.write(buffer, 0, read)
                }
            }
            output.toByteArray()
        } finally { buffer.fill(0) }
    }
    suspend fun previewFile(token: String, destination: java.io.File, maximum: Long = 512L * 1024 * 1024, cloud: CloudAccess? = null) = execute(downloadRequest(token, cloud = cloud, preview = true).build(), downloadClient) { response ->
        val body = response.body ?: throw ProtocolException()
        if (body.contentLength() > maximum) throw ProtocolException("Download this PDF to view it.")
        val buffer = ByteArray(64 * 1024)
        try {
            destination.outputStream().use { output -> body.byteStream().use { input ->
                var bytes = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    bytes += read; if (bytes > maximum) throw ProtocolException("Download this PDF to view it.")
                    output.write(buffer, 0, read)
                }
            } }
        } finally { buffer.fill(0) }
    }
    suspend fun head(token: String, sessionToken: String? = null, cloud: CloudAccess? = null): DownloadMetadata = execute(downloadRequest(token, sessionToken, cloud).head().build()) {
        val size = it.header("Content-Length")?.toLongOrNull()
        val etag = it.header("ETag")
        val match = etag?.let { value -> Regex("\"([a-f0-9]{64})-[0-9]+\"").matchEntire(value) }
        if (size == null || size !in 0..MAX_SAFE_BYTES || match == null || it.header("Accept-Ranges") != "bytes") throw ProtocolException()
        DownloadMetadata(size, etag, match.groupValues[1])
    }
    suspend fun range(token: String, metadata: DownloadMetadata, start: Long, end: Long, sessionToken: String? = null, cloud: CloudAccess? = null, progress: (Long) -> Unit = {}): ByteArray {
        require(start >= 0 && end >= start && end < metadata.size && end - start < 8L * 1024 * 1024)
        val request = downloadRequest(token, sessionToken, cloud).header("Range", "bytes=$start-$end")
            .header("If-Range", metadata.etag).header("Accept-Encoding", "identity").build()
        return execute(request, downloadClient) { response ->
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
                    val count = stream.read(bytes, position, minOf(64 * 1024, bytes.size - position))
                    if (count < 0) throw IOException("The download was interrupted. Resume to try again.")
                    if (count > 0) { position += count; progress(position.toLong()) }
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
