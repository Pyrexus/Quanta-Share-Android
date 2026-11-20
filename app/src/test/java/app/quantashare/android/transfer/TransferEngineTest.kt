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
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import okio.ByteString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TransferEngineTest {
    private lateinit var server: MockWebServer
    private lateinit var webServer: MockWebServer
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
    private var loseReceipt = false
    private var writingChecks = 0
    private var wrongCheckpointHash = false
    private var transientPartFailures = 0
    private var transientDownloadFailures = 0
    private var slowReceipt = false
    private var oneTimeDownload = false
    private var sessionCalls = 0
    private var claimedSession: String? = null
    private var completionDigest = false
    @Volatile private var streamEnabled = false
    @Volatile private var stallStream = false
    private val sourceReadBytes = AtomicLong()
    @Volatile private var initializationReadBytes = -1L
    @Volatile private var firstFrameReadBytes = -1L
    private val firstStreamFrame = CompletableDeferred<Unit>()
    private val receivedPart = CompletableDeferred<Unit>()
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
        webServer = MockWebServer().apply { useHttps(serverCertificates.sslSocketFactory(), false); start() }
        api = QuantaApi(UrlPolicy(server.url("/").toString(), webServer.url("/").toString()), OkHttpClient.Builder().sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager).build())
        engine = TransferEngine(repository, cache, api, object : ContentAccess {
            override fun source(uri: String) = object : ByteArrayInputStream(sourceBytes) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(buffer, offset, length).also { if (it > 0) sourceReadBytes.addAndGet(it.toLong()) }
                override fun read(): Int = super.read().also { if (it >= 0) sourceReadBytes.incrementAndGet() }
            }
            override fun destination(uri: String) = ByteArrayOutputStream().also { saved = it }
        })
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/v1/public/shares/$token/download-session" -> {
                        val proposed = request.getHeader("X-Download-Session")
                        if (proposed == null || proposed.length != 43 || repository.state.value.records.none { it.downloadSession == proposed }) return MockResponse().setResponseCode(400)
                        if (claimedSession != null && proposed != claimedSession) return MockResponse().setResponseCode(410)
                        claimedSession = proposed
                        sessionCalls++
                        if (sessionCalls == 1) MockResponse().setResponseCode(503)
                        else json("{\"session_token\":\"$proposed\",\"download_url\":\"${api.urls.downloadUrl(token)}\",\"expires_at\":${System.currentTimeMillis() + 600_000}}")
                    }
                    path == "/v1/public/uploads" && request.method == "POST" -> {
                        initializationReadBytes = sourceReadBytes.get()
                        declaredSize = sourceBytes.size.toLong()
                        json("{\"id\":\"$uploadId\",\"upload_token\":\"$token\",\"part_size\":$partSize,\"total_parts\":${(declaredSize + partSize - 1) / partSize}${if (streamEnabled) ",\"upload_transport\":\"websocket\"" else ""}}", 201)
                    }
                    path.endsWith("/stream") && streamEnabled -> streamResponse()
                    path.contains("/parts/") -> {
                        val number = path.substringAfterLast('/').toLong(); val bytes = request.body.readByteArray()
                        if (request.getHeader("Authorization") != "Bearer $token" || request.getHeader("X-Part-SHA256") != MessageDigest.getInstance("SHA-256").digest(bytes).hex()) return MockResponse().setResponseCode(401)
                        if (transientPartFailures > 0) { transientPartFailures--; return MockResponse().setResponseCode(503) }
                        parts[number] = bytes
                        receivedPart.complete(Unit)
                        if (loseReceipt) { loseReceipt = false; return MockResponse().setResponseCode(503) }
                        json("{\"part_number\":$number,\"size\":${bytes.size + if (badReceipt) 1 else 0}}")
                            .apply { if (slowReceipt) setHeadersDelay(2, java.util.concurrent.TimeUnit.SECONDS) }
                    }
                    path.endsWith("/complete") -> {
                        completedCalls++
                        if (pendingCompletion && completedCalls == 1) json("{\"state\":\"finalizing\",\"retry_after\":1}", 202)
                        else {
                            val sha = if (badHash) "0".repeat(64) else MessageDigest.getInstance("SHA-256").digest(sourceBytes).hex()
                            json("{\"file\":{\"id\":\"$uploadId\",\"name\":\"fixture.bin\",\"size\":$declaredSize,\"mime\":\"application/octet-stream\"${if (completionDigest) ",\"sha256\":\"$sha\"" else ""}},\"share\":{\"token\":\"$token\",\"url\":\"${api.urls.shareUrl(token)}\",\"download_url\":\"${api.urls.downloadUrl(token)}\"}}")
                        }
                    }
                    path == "/v1/public/uploads/$uploadId" -> {
                        val state = if (writingChecks > 0) "writing" else "ready"
                        if (writingChecks > 0) writingChecks--
                        val checkpoint = parts.keys.sorted().joinToString(",") {
                            val sha = if (wrongCheckpointHash) "0".repeat(64) else MessageDigest.getInstance("SHA-256").digest(parts.getValue(it)).hex()
                            "{\"part_number\":$it,\"status\":\"$state\",\"size\":${parts.getValue(it).size},\"hash\":\"$sha\"}"
                        }
                        json("{\"id\":\"$uploadId\",\"state\":\"uploading\",\"parts\":[$checkpoint],\"part_size\":$partSize,\"total_parts\":${(declaredSize + partSize - 1) / partSize},\"expires_at\":${System.currentTimeMillis() + 600_000}${if (streamEnabled) ",\"upload_transport\":\"websocket\"" else ""}}")
                    }
                    path == "/s/$token/download" -> {
                        if (completionDigest) return MockResponse().setResponseCode(410)
                        if (oneTimeDownload && request.getHeader("X-Download-Session") != claimedSession) return MockResponse().setResponseCode(410)
                        if (request.method == "GET" && transientDownloadFailures > 0) { transientDownloadFailures--; return MockResponse().setResponseCode(503) }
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
    @Test fun oneTimeDownloadPersistsClaimBeforeRequestAndRetriesLostResponseWithoutSpendingAnotherUse() = runBlocking {
        sourceBytes = ByteArray(4 * 1024 * 1024 + 31) { (it % 251).toByte() }
        oneTimeDownload = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.DOWNLOAD, name = "once.bin", size = sourceBytes.size.toLong(),
            shareToken = token, destinationUri = "content://test/download", oneTimeShare = true)))
        engine.run(id, 0) {}
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertEquals(2, sessionCalls)
        assertNotNull(claimedSession)
        assertNull(repository.record(id)?.downloadSession)
        assertArrayEquals(sourceBytes, saved.toByteArray())
    }
    private fun streamResponse(): MockResponse = MockResponse().setHeader("Sec-WebSocket-Protocol", "quanta-upload-v1")
        .withWebSocketUpgrade(object : WebSocketListener() {
            private var received = parts.values.sumOf { it.size.toLong() }
            private var durable = received
            private var pending = ByteArrayOutputStream()
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                webSocket.send("{\"type\":\"ready\",\"offset\":$durable,\"size\":$declaredSize,\"part_size\":$partSize,\"window_bytes\":${2 * partSize},\"frame_bytes\":262144}")
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (firstFrameReadBytes < 0) firstFrameReadBytes = sourceReadBytes.get()
                firstStreamFrame.complete(Unit)
                val data = bytes.toByteArray()
                var position = 0
                while (position < data.size) {
                    val count = minOf(data.size - position, partSize.toInt() - pending.size())
                    pending.write(data, position, count); position += count; received += count
                    if (pending.size() == partSize.toInt() || received == declaredSize) {
                        if (!stallStream) { parts[durable / partSize] = pending.toByteArray(); durable = received }
                        pending = ByteArrayOutputStream()
                    }
                }
                webSocket.send("{\"type\":\"ack\",\"received\":$received,\"committed\":$durable}")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("finish")) {
                    if (durable != declaredSize) { webSocket.close(1008, "Incomplete fixture upload"); return }
                    webSocket.send("{\"type\":\"complete\",\"committed\":$durable}")
                    webSocket.close(1000, "Done")
                } else webSocket.send("{\"type\":\"pong\"}")
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
        })

    @Test fun knownSizeStreamInitializesAndSendsBeforePreparingTheWholeFile() = runBlocking {
        streamEnabled = true
        sourceBytes = ByteArray(5 * 1024 * 1024 + 17) { (it % 251).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "continuous.bin", size = sourceBytes.size.toLong(), sourceUri = "content://fixture/source")))
        engine.run(id, 0)
        assertEquals(0L, initializationReadBytes)
        assertTrue(firstFrameReadBytes in 1 until sourceBytes.size.toLong())
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertArrayEquals(sourceBytes, parts.keys.sorted().fold(ByteArray(0)) { acc, key -> acc + parts.getValue(key) })
        assertEquals(MessageDigest.getInstance("SHA-256").digest(sourceBytes).hex(), repository.record(id)?.sha256)
        assertNull(repository.record(id)?.sourceUri); assertFalse(cache.exists(id))
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList()
        assertEquals(1, requests.count { it.path?.endsWith("/stream") == true })
        assertFalse(requests.any { it.path?.contains("/parts/") == true })
    }

    @Test fun interruptedStreamKeepsItsPartialJournalAndResumesWithoutAnotherInitialization() = runBlocking {
        streamEnabled = true; stallStream = true
        sourceBytes = ByteArray(5 * 1024 * 1024 + 17) { (it % 241).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "resume-stream.bin", size = sourceBytes.size.toLong(), sourceUri = "content://fixture/source")))
        val transfer = launch { engine.run(id, 0) }
        withTimeout(10_000) { firstStreamFrame.await() }
        withTimeout(5_000) { transfer.cancelAndJoin() }
        val paused = checkNotNull(repository.record(id))
        assertEquals(TransferStatus.PAUSED, paused.status); assertEquals(uploadId, paused.uploadId)
        assertTrue(paused.cachedBytes in 1 until paused.size); assertFalse(paused.cacheReady)
        assertNotNull(paused.sourceUri); assertTrue(cache.exists(id))
        stallStream = false
        repository.update(id) { it.copy(status = TransferStatus.QUEUED, epoch = 1) }
        engine.run(id, 1)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertArrayEquals(sourceBytes, parts.keys.sorted().fold(ByteArray(0)) { acc, key -> acc + parts.getValue(key) })
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList()
        assertEquals(1, requests.count { it.path == "/v1/public/uploads" })
        assertEquals(2, requests.count { it.path?.endsWith("/stream") == true })
    }

    @Test fun resumedPartialJournalRejectsAChangedSourceBeforePublishing() = runBlocking {
        streamEnabled = true; stallStream = true
        sourceBytes = ByteArray(5 * 1024 * 1024 + 17) { (it % 211).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "changed-stream.bin", size = sourceBytes.size.toLong(), sourceUri = "content://fixture/source")))
        val transfer = launch { engine.run(id, 0) }
        withTimeout(10_000) { firstStreamFrame.await() }
        withTimeout(5_000) { transfer.cancelAndJoin() }
        sourceBytes = sourceBytes.copyOf().also { it[0] = (it[0] + 1).toByte() }; stallStream = false
        repository.update(id) { it.copy(status = TransferStatus.QUEUED, epoch = 1) }
        engine.run(id, 1)
        assertEquals(TransferStatus.FAILED, repository.record(id)?.status)
        assertEquals("FILE_CHANGED", repository.record(id)?.errorCode)
        assertEquals(0, completedCalls); assertNull(repository.record(id)?.shareUrl)
    }
    private fun json(data: String, code: Int = 200) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody("{\"data\":$data}")
    @Test fun authenticatedCompletionDigestAllowsRecoveryAfterShareExpiry() = runBlocking {
        completionDigest = true
        sourceBytes = ByteArray(4096) { (it % 251).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "expired.bin", sourceUri = "content://fixture/source", size = sourceBytes.size.toLong())))
        engine.run(id, 0)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
    }
    @Test fun authenticatedCompletionStillRejectsADifferentStoredDigest() = runBlocking {
        completionDigest = true; badHash = true
        sourceBytes = ByteArray(4096) { (it % 251).toByte() }
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "mismatch.bin", sourceUri = "content://fixture/source", size = sourceBytes.size.toLong())))
        engine.run(id, 0)
        assertEquals(TransferStatus.FAILED, repository.record(id)?.status)
        assertEquals("HASH_MISMATCH", repository.record(id)?.errorCode)
        assertNull(repository.record(id)?.shareUrl)
    }
    @After fun tearDown() {
        scope.cancel()
        try { assertEquals("Resumed transfers must not route through canonical web links", 0, webServer.requestCount) }
        finally { server.shutdown(); webServer.shutdown() }
    }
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
    @Test fun lostReceiptPollsAWritingPartThenAcceptsItsVerifiedCheckpointWithoutResending() = runBlocking {
        sourceBytes = ByteArray(4_097) { 37 }; loseReceipt = true; writingChecks = 1
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "recovery.bin", sourceUri = "content://fixture/source")))
        val messages = java.util.concurrent.ConcurrentLinkedQueue<String>()
        engine.run(id, 0) { it.error?.let(messages::add) }
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertTrue(messages.any { it.contains("Continuing automatically") })
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList()
        assertEquals(1, requests.count { it.path?.contains("/parts/") == true })
        assertEquals(1, requests.count { it.path == "/v1/public/uploads" })
        assertEquals(2, requests.count { it.path?.contains("cursor=0") == true })
        assertArrayEquals(sourceBytes, parts[0])
    }
    @Test fun recoversAfterMoreThanTheOldThreeAttemptLimit() = runBlocking {
        sourceBytes = ByteArray(4_097) { 19 }; transientPartFailures = 3
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "mobile.bin", sourceUri = "content://fixture/source")))
        engine.run(id, 0)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertArrayEquals(sourceBytes, parts[0])
    }
    @Test fun mismatchedRecoveryHashNeverPublishesALink() = runBlocking {
        sourceBytes = ByteArray(4_097) { 23 }; loseReceipt = true; wrongCheckpointHash = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "protected.bin", sourceUri = "content://fixture/source")))
        engine.run(id, 0)
        assertEquals(TransferStatus.FAILED, repository.record(id)?.status)
        assertEquals("RESPONSE_INVALID", repository.record(id)?.errorCode)
        assertNull(repository.record(id)?.shareUrl)
        assertEquals(0, completedCalls)
        assertTrue(cache.exists(id))
    }
    @Test fun cancellingAWaitingUploadRetainsItsSessionAndResumeDoesNotCreateAnother() = runBlocking {
        sourceBytes = ByteArray(4_097) { 31 }; slowReceipt = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "pause.bin", sourceUri = "content://fixture/source")))
        val transfer = launch { engine.run(id, 0) }
        withTimeout(5_000) { receivedPart.await() }
        withTimeout(2_000) { transfer.cancelAndJoin() }
        assertEquals(TransferStatus.PAUSED, repository.record(id)?.status)
        assertEquals(uploadId, repository.record(id)?.uploadId)
        assertTrue(cache.exists(id))
        slowReceipt = false
        repository.update(id) { it.copy(status = TransferStatus.QUEUED, epoch = 1) }
        engine.run(id, 1)
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList()
        assertEquals(1, requests.count { it.path == "/v1/public/uploads" })
        assertEquals(1, requests.count { it.path?.contains("/parts/") == true })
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
    @Test fun downloadRecoversBeyondThreeFailuresWithoutChangingItsRangeOrSession() = runBlocking {
        sourceBytes = ByteArray(1024 * 1024 + 31) { (it % 241).toByte() }
        transientDownloadFailures = 3
        oneTimeDownload = true
        val id = UUID.randomUUID().toString()
        val messages = java.util.concurrent.ConcurrentLinkedQueue<String>()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.DOWNLOAD, name = "recover.bin", size = sourceBytes.size.toLong(),
            shareToken = token, destinationUri = "content://fixture/destination", oneTimeShare = true)))
        engine.run(id, 0) { if (it.errorCode == "DOWNLOAD_RETRY") it.error?.let(messages::add) }
        assertEquals(TransferStatus.COMPLETE, repository.record(id)?.status)
        assertArrayEquals(sourceBytes, saved.toByteArray())
        assertTrue(messages.any { it.contains("Retrying automatically") })
        val requests = generateSequence { server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) }.toList().filter { it.method == "GET" }
        assertEquals(4, requests.size)
        assertEquals(1, requests.map { it.getHeader("Range") }.distinct().size)
        assertTrue(requests.all { it.getHeader("X-Download-Session") == claimedSession })
        assertEquals(2, sessionCalls)
        assertFalse(cache.exists(id))
    }
    @Test fun neverSavesUnverifiedDownloadedContentAndIgnoresStaleJobs() = runBlocking {
        sourceBytes = ByteArray(501) { 7 }; badHash = true
        val id = UUID.randomUUID().toString()
        repository.add(listOf(TransferRecord(id, kind = TransferKind.DOWNLOAD, name = "a.bin", size = 501, shareToken = token, destinationUri = "content://fixture/destination", epoch = 2)))
        engine.run(id, 1); assertEquals(0, server.requestCount)
        engine.run(id, 2); assertEquals(TransferStatus.FAILED, repository.record(id)?.status); assertEquals(0, saved.size())
    }
}
