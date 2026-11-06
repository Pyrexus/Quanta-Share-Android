package app.quantashare.android.transfer

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UrlPolicy
import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.security.VaultCipher
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TransferEngineTest {
    private lateinit var server: MockWebServer
    private lateinit var api: QuantaApi
    private lateinit var repository: TransferRepository
    private lateinit var cache: EncryptedFileCache
    private lateinit var engine: TransferEngine
    private lateinit var scope: CoroutineScope
    private var sourceBytes = ByteArray(0)
    private var saved = ByteArrayOutputStream()
    private val parts = ConcurrentHashMap<Long, ByteArray>()
    private val uploadId = UUID.randomUUID().toString()
    private val token = "z".repeat(43)
    private var declaredSize = 0L
    private var badReceipt = false
    private var badHash = false
    private var pendingCompletion = false
    private var completedCalls = 0
    private val partSize = 1024 * 1024L
    @Before fun setUp() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = VaultCipher { key }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val root = Files.createTempDirectory("quanta-engine").toFile()
        repository = TransferRepository(root.resolve("vault"), vault, scope); repository.awaitLoaded()
        cache = EncryptedFileCache(root.resolve("cache"), vault)
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serverCertificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val clientCertificates = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        server = MockWebServer().apply { useHttps(serverCertificates.sslSocketFactory(), false); start() }
        api = QuantaApi(UrlPolicy(server.url("/").toString()), OkHttpClient.Builder().sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager).build())
        engine = TransferEngine(repository, cache, api, object : ContentAccess {
            override fun source(uri: String) = ByteArrayInputStream(sourceBytes)
            override fun destination(uri: String) = ByteArrayOutputStream().also { saved = it }
        })
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/v1/public/uploads" && request.method == "POST" -> {
                        declaredSize = sourceBytes.size.toLong()
                        json("{\"id\":\"$uploadId\",\"upload_token\":\"$token\",\"part_size\":$partSize,\"total_parts\":${(declaredSize + partSize - 1) / partSize}}", 201)
                    }
                    path.contains("/parts/") -> {
                        val number = path.substringAfterLast('/').toLong(); val bytes = request.body.readByteArray()
                        if (request.getHeader("Authorization") != "Bearer $token" || request.getHeader("X-Part-SHA256") != MessageDigest.getInstance("SHA-256").digest(bytes).hex()) return MockResponse().setResponseCode(401)
                        parts[number] = bytes
                        json("{\"part_number\":$number,\"size\":${bytes.size + if (badReceipt) 1 else 0}}")
                    }
                    path.endsWith("/complete") -> {
                        completedCalls++
                        if (pendingCompletion && completedCalls == 1) json("{\"state\":\"finalizing\",\"retry_after\":1}", 202)
                        else json("{\"file\":{\"id\":\"$uploadId\",\"name\":\"fixture.bin\",\"size\":$declaredSize,\"mime\":\"application/octet-stream\"},\"share\":{\"token\":\"$token\",\"url\":\"${api.urls.shareUrl(token)}\",\"download_url\":\"${api.urls.downloadUrl(token)}\"}}")
                    }
                    path == "/v1/public/uploads/$uploadId" -> json("{\"id\":\"$uploadId\",\"state\":\"uploading\",\"parts\":[${parts.keys.sorted().joinToString(",") { "{\"part_number\":$it,\"status\":\"ready\"}" }}],\"part_size\":$partSize,\"total_parts\":${(declaredSize + partSize - 1) / partSize},\"expires_at\":${System.currentTimeMillis() + 600_000}}")
                    path == "/s/$token/download" -> {
                        val remote = if (parts.isEmpty()) sourceBytes else parts.keys.sorted().fold(ByteArray(0)) { acc, key -> acc + parts.getValue(key) }
                        val sha = if (badHash) "0".repeat(64) else MessageDigest.getInstance("SHA-256").digest(remote).hex()
                        val etag = "\"$sha-1\""
                        if (request.method == "HEAD") MockResponse().setHeader("Content-Length", remote.size).setHeader("ETag", etag).setHeader("Accept-Ranges", "bytes")
                        else {
                            val range = request.getHeader("Range")!!.substringAfter("bytes=").split('-')
                            val start = range[0].toInt(); val end = range[1].toInt()
                            MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes $start-$end/${remote.size}")
                                .setBody(Buffer().write(remote.copyOfRange(start, end + 1)))
                        }
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
    }
    private fun json(data: String, code: Int = 200) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody("{\"data\":$data}")
    @After fun tearDown() { scope.cancel(); server.shutdown() }
    @Test fun uploadsAnImmutableEncryptedSnapshotAndPollsThenVerifiesBeforeSharing() = runBlocking {
        sourceBytes = ByteArray(2 * 1024 * 1024 + 31) { (it % 251).toByte() }; pendingCompletion = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "fixture.custom", sourceUri = "content://fixture/source", size = sourceBytes.size.toLong())))
        engine.run(id, 0)
        val result = repository.record(id)!!
        assertEquals(TransferStatus.COMPLETE, result.status); assertEquals(2, completedCalls)
        assertEquals(api.urls.shareUrl(token), result.shareUrl); assertNull(result.uploadToken); assertNull(result.sourceUri)
        assertEquals("content://fixture/source", result.localUri)
        assertEquals("content://fixture/source", repository.localSource(token))
        assertEquals(3, parts.size); assertArrayEquals(sourceBytes, parts.keys.sorted().fold(ByteArray(0)) { acc, key -> acc + parts.getValue(key) })
        assertFalse(cache.exists(id))
    }
    @Test fun supportsZeroByteFilesWithoutSendingAnInvalidEmptyPart() = runBlocking {
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "empty.bin", sourceUri = "content://fixture/source", size = 0)))
        engine.run(id, 0)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status); assertTrue(parts.isEmpty())
    }
    @Test fun neverPublishesALinkWithAWrongReceiptOrRemoteHash() = runBlocking {
        sourceBytes = ByteArray(2017) { 7 }; badReceipt = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "a.bin", sourceUri = "content://fixture/source")))
        engine.run(id, 0)
        assertEquals(TransferStatus.FAILED, repository.record(id)?.status); assertNull(repository.record(id)?.shareUrl)
        badReceipt = false; badHash = true
        repository.update(id) { it.copy(status = TransferStatus.QUEUED, epoch = 1) }
        engine.run(id, 1)
        assertEquals("HASH_MISMATCH", repository.record(id)?.errorCode); assertNull(repository.record(id)?.shareUrl)
        assertTrue(cache.exists(id))
    }
    @Test fun resumesOnlyMissingPartsFromThePrivateSnapshot() = runBlocking {
        sourceBytes = ByteArray(2 * 1024 * 1024 + 17) { (it % 211).toByte() }
        declaredSize = sourceBytes.size.toLong(); parts[0] = sourceBytes.copyOf(partSize.toInt())
        val id = UUID.randomUUID().toString(); cache.create(id); cache.append(id, sourceBytes, 0)
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "resume.bin", status = TransferStatus.PAUSED, cacheReady = true,
            size = declaredSize, cachedBytes = declaredSize, sha256 = MessageDigest.getInstance("SHA-256").digest(sourceBytes).hex(), uploadId = uploadId, uploadToken = token, partSize = partSize)))
        engine.run(id, 0)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList()
        assertFalse(requests.any { it.path?.endsWith("/parts/0") == true })
        assertTrue(requests.any { it.path?.endsWith("/parts/1") == true })
    }
    @Test fun downloadsAcrossMultipleBoundedRangesAndSavesOnlyVerifiedBytes() = runBlocking {
        sourceBytes = ByteArray(8 * 1024 * 1024 + 4099) { (it % 241).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.DOWNLOAD, name = "received.bin", size = sourceBytes.size.toLong(), shareToken = token, destinationUri = "content://fixture/destination")))
        engine.run(id, 0)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status); assertArrayEquals(sourceBytes, saved.toByteArray()); assertFalse(cache.exists(id))
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList().filter { it.method == "GET" }
        assertEquals(2, requests.size); assertEquals("bytes=8388608-8392706", requests.last().getHeader("Range"))
    }
    @Test fun neverSavesUnverifiedDownloadedContentAndIgnoresStaleJobs() = runBlocking {
        sourceBytes = ByteArray(501) { 7 }; badHash = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.DOWNLOAD, name = "a.bin", size = 501, shareToken = token, destinationUri = "content://fixture/destination", epoch = 2)))
        engine.run(id, 1); assertEquals(0, server.requestCount)
        engine.run(id, 2); assertEquals(TransferStatus.FAILED, repository.record(id)?.status); assertEquals(0, saved.size())
    }
}
