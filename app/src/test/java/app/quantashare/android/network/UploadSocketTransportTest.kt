package app.quantashare.android.network

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.ByteString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class UploadSocketTransportTest {
    private lateinit var server: MockWebServer
    private lateinit var webServer: MockWebServer
    private lateinit var transport: OkHttpClient
    private lateinit var api: QuantaApi
    private val id = UUID.randomUUID().toString()
    private val token = "s".repeat(43)
    private val partSize = 1024 * 1024L
    @Before fun setUp() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer().apply { useHttps(serverTls.sslSocketFactory(), false); start() }
        webServer = MockWebServer().apply { useHttps(serverTls.sslSocketFactory(), false); start() }
        transport = OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager).build()
        api = QuantaApi(UrlPolicy(server.url("/").toString(), webServer.url("/").toString()), transport)
    }
    @After fun tearDown() {
        try { assertEquals("Upload connections must stay on the API origin", 0, webServer.requestCount) }
        finally { server.shutdown(); webServer.shutdown() }
    }
    private fun ready(size: Long, offset: Long = 0) = """{"type":"ready","offset":$offset,"size":$size,"part_size":$partSize,"window_bytes":${2 * partSize},"frame_bytes":262144}"""
    private fun upgrade(listener: WebSocketListener) { server.enqueue(MockResponse().withWebSocketUpgrade(listener).setHeader("Sec-WebSocket-Protocol", "quanta-upload-v1")) }

    @Test fun usesOneConnectionWithBoundedFramesAndReceivesAheadOfDurableStorage() = runBlocking {
        val data = ByteArray((3 * partSize + 37).toInt()) { (it % 251).toByte() }
        val actual = ByteArrayOutputStream(); var received = 0L; var durable = 0L; var peakAhead = 0L; var largest = 0
        val saved = mutableListOf<Long>(); var progress = 0L
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(data.size.toLong())) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                actual.write(bytes.toByteArray()); received += bytes.size; largest = maxOf(largest, bytes.size)
                peakAhead = maxOf(peakAhead, received - durable)
                if (received >= 2 * partSize) durable = if (received == data.size.toLong()) received else received / partSize * partSize
                webSocket.send("""{"type":"ack","received":$received,"committed":$durable}""")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                assertEquals("finish", Json.parseToJsonElement(text).jsonObject["type"]?.jsonPrimitive?.content)
                webSocket.send("""{"type":"complete","committed":$received}""")
            }
        })
        api.streamUpload(id, token, data.size.toLong(), partSize, { offset -> ByteArrayInputStream(data).apply { skip(offset) } }, { progress = it }, { saved.add(it) })
        assertArrayEquals(data, actual.toByteArray()); assertEquals(data.size.toLong(), progress); assertEquals(data.size.toLong(), saved.last())
        assertEquals(2 * partSize, peakAhead); assertTrue(largest <= 256 * 1024)
        assertTrue(saved.zipWithNext().all { (a, b) -> b >= a })
        val request = server.takeRequest()
        assertEquals("/v1/public/uploads/$id/stream", request.path)
        assertEquals("quanta-upload-v1, bearer.$token", request.getHeader("Sec-WebSocket-Protocol"))
        assertNull(request.getHeader("Authorization")); assertFalse(request.path.orEmpty().contains(token)); assertEquals(1, server.requestCount)
        assertEquals(api.urls.origin.toString().removeSuffix("/"), request.getHeader("Origin"))
    }

    @Test fun resumesAtServerCheckpointWithTheSameUploadCapability() = runBlocking {
        val data = ByteArray((2 * partSize + 31).toInt()) { (it % 239).toByte() }
        val actual = ByteArrayOutputStream(); val offsets = mutableListOf<Long>()
        upgrade(object : WebSocketListener() {
            var received = partSize
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(data.size.toLong(), partSize)) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                received += bytes.size; actual.write(bytes.toByteArray())
                val committed = if (received == data.size.toLong()) received else received / partSize * partSize
                webSocket.send("""{"type":"ack","received":$received,"committed":$committed}""")
            }
            override fun onMessage(webSocket: WebSocket, text: String) { webSocket.send("""{"type":"complete","committed":$received}""") }
        })
        api.streamUpload(id, token, data.size.toLong(), partSize, { offset -> offsets.add(offset); ByteArrayInputStream(data).apply { skip(offset) } }, {}, {})
        assertEquals(listOf(partSize), offsets); assertArrayEquals(data.copyOfRange(partSize.toInt(), data.size), actual.toByteArray())
    }

    @Test fun rejectsAnAcknowledgmentForBytesThatWereNeverSent() = runBlocking {
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(ready(1)); webSocket.send("""{"type":"ack","received":2,"committed":2}""")
            }
        })
        val error = runCatching { api.streamUpload(id, token, 1, partSize, { ByteArrayInputStream(byteArrayOf(1)) }, {}, {}) }.exceptionOrNull()
        assertTrue(error is ProtocolException)
    }

    @Test fun cancellationClosesTheSocketAndLocalReaderWhileWaitingForCredits() = runBlocking {
        val closed = AtomicBoolean(false)
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(3 * partSize)) }
        })
        val failure = runCatching {
            withTimeout(1000) {
                api.streamUpload(id, token, 3 * partSize, partSize, { object : ByteArrayInputStream(ByteArray((3 * partSize).toInt())) {
                    override fun close() { closed.set(true); super.close() }
                } }, {}, {})
            }
        }.exceptionOrNull()
        assertTrue(failure is TimeoutCancellationException); assertTrue(closed.get())
    }

    @Test fun healthyStreamingOutlivesTheMetadataCallDeadline() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 50, streamProgressMillis = 2000))
        val size = 1024 * 1024L
        upgrade(object : WebSocketListener() {
            var received = 0L
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(size)) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                Thread.sleep(40); received += bytes.size
                webSocket.send("""{"type":"ack","received":$received,"committed":${if (received == size) size else 0}}""")
            }
            override fun onMessage(webSocket: WebSocket, text: String) { webSocket.send("""{"type":"complete","committed":$size}""") }
        })
        timed.streamUpload(id, token, size, partSize, { ByteArrayInputStream(ByteArray(size.toInt())) }, {}, {})
    }

    @Test fun serverStorageErrorRemainsRetryableWithoutClaimingCompletion() = runBlocking {
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send("""{"type":"error","code":"PART_BUSY","status":409}""") }
        })
        val error = runCatching { api.streamUpload(id, token, 1, partSize, { ByteArrayInputStream(byteArrayOf(1)) }, {}, {}) }.exceptionOrNull()
        assertTrue(error is ApiException && error.retryable)
    }

    @Test fun stalledConnectionTimesOutEvenWithPongMessages() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(streamProgressMillis = 200))
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(3 * partSize)); webSocket.send("""{"type":"pong"}""") }
        })
        val error = runCatching { withTimeout(3000) { timed.streamUpload(id, token, 3 * partSize, partSize, { ByteArrayInputStream(ByteArray((3 * partSize).toInt())) }, {}, {}) } }.exceptionOrNull()
        assertTrue(error is IOException); assertFalse(error is TimeoutCancellationException)
    }

    @Test fun handshakeTimesOutBeforeReadingTheSelectedFile() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(streamHandshakeMillis = 200, streamProgressMillis = 2000))
        val opened = AtomicBoolean(false)
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send("""{"type":"pong"}""") }
        })
        val error = runCatching { withTimeout(3000) {
            timed.streamUpload(id, token, 1, partSize, { opened.set(true); ByteArrayInputStream(byteArrayOf(1)) }, {}, {})
        } }.exceptionOrNull()
        assertTrue(error is java.net.SocketTimeoutException); assertFalse(opened.get())
    }

    @Test fun rejectsChangedSizeBeforeFinishingTheStream() = runBlocking {
        val finished = AtomicBoolean(false)
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(1)) }
            override fun onMessage(webSocket: WebSocket, text: String) { finished.set(true) }
        })
        val error = runCatching { api.streamUpload(id, token, 1, partSize, { ByteArrayInputStream(byteArrayOf(1, 2)) }, {}, {}) }.exceptionOrNull()
        assertTrue(error is ProtocolException); assertFalse(finished.get())
    }

    private class CloseReleasedInput : InputStream() {
        val started = AtomicBoolean(false)
        val readingStarted = CountDownLatch(1)
        val closed = AtomicBoolean(false)
        private val lock = Object()
        override fun read(): Int = read(ByteArray(1), 0, 1)
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            started.set(true)
            readingStarted.countDown()
            synchronized(lock) {
                while (!closed.get()) {
                    try { lock.wait() } catch (_: InterruptedException) { /* Provider ignores thread interruption. */ }
                }
            }
            return -1
        }
        override fun close() { synchronized(lock) { closed.set(true); lock.notifyAll() } }
    }

    @Test(timeout = 15000) fun cancellationClosesAProviderThatIgnoresThreadInterruption() = runBlocking {
        val input = CloseReleasedInput()
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(ready(1)) }
        })
        val transfer = launch { api.streamUpload(id, token, 1, partSize, { input }, {}, {}) }
        try {
            // Begin the cancellation test after the provider is actually blocked.
            // Slow TLS setup on a busy runner must not stand in for this condition.
            assertTrue("The upload must reach its source reader", withContext(Dispatchers.IO) { input.readingStarted.await(10, TimeUnit.SECONDS) })
            withTimeout(2000) { transfer.cancelAndJoin() }
            assertTrue(transfer.isCancelled); assertTrue(input.started.get()); assertTrue(input.closed.get())
        } finally { transfer.cancelAndJoin() }
    }

    @Test(timeout = 5000) fun serverFailureClosesBlockedProviderAndKeepsTheStorageErrorCode() = runBlocking {
        val input = CloseReleasedInput()
        val connected = CompletableDeferred<WebSocket>()
        upgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(ready(1))
                connected.complete(webSocket)
            }
        })
        val serverError = launch(Dispatchers.IO) {
            val webSocket = connected.await()
            check(input.readingStarted.await(3, TimeUnit.SECONDS)) { "The upload reader did not start." }
            webSocket.send("""{"type":"error","code":"PART_BUSY","status":409}""")
        }
        val error = runCatching { api.streamUpload(id, token, 1, partSize, { input }, {}, {}) }.exceptionOrNull()
        serverError.join()
        assertTrue(error is ApiException); assertEquals("PART_BUSY", (error as ApiException).code)
        assertTrue(input.started.get()); assertTrue(input.closed.get())
    }
}
