package app.quantashare.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.quantashare.android.network.CloudAccess
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UploadCapability
import app.quantashare.android.network.UrlPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import okio.ByteString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic HTTPS contracts on Android: API transport and canonical web use different origins. */
@RunWith(AndroidJUnit4::class)
class ApiOriginsTest {
    private lateinit var server: MockWebServer
    private lateinit var web: MockWebServer
    private lateinit var api: QuantaApi
    private val token = "abcdefgh"
    private val uploadToken = "u".repeat(43)
    private val session = "d".repeat(43)
    private val owner = "p".repeat(43)
    private val id = UUID.randomUUID().toString()
    private val bytes = ByteArray(20) { it.toByte() }
    private val etag = "\"${MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }}-1\""

    @Before fun setUp() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer().apply { useHttps(serverTls.sslSocketFactory(), false); start() }
        web = MockWebServer().apply { useHttps(serverTls.sslSocketFactory(), false); start() }
        api = QuantaApi(UrlPolicy(server.url("/").toString(), web.url("/").toString()),
            OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager).build())
    }
    @After fun tearDown() {
        try { assertEquals("The web origin must not receive API credentials or transport requests", 0, web.requestCount) }
        finally { server.shutdown(); web.shutdown() }
    }
    private fun reply(data: String) { server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("{\"data\":$data}")) }
    private fun head() = MockResponse().setHeader("Content-Length", bytes.size).setHeader("ETag", etag).setHeader("Accept-Ranges", "bytes")
    private fun share() = """{"token":"$token","url":"${api.urls.shareUrl(token)}","download_url":"${api.urls.downloadUrl(token)}","one_time":true}"""

    @Test fun oneTimeClaimAndResumedRangesUseApiHeadersWithoutWebCookies() = runBlocking {
        reply("""{"name":"fixture.bin","size":20,"mime":"application/octet-stream","created_at":1,"download_url":"${api.urls.downloadUrl(token)}","one_time":true}""")
        assertEquals(web.url("/s/$token/download").toString(), api.share(token).download_url)
        assertEquals("/v1/public/shares/$token", server.takeRequest().path)
        server.enqueue(MockResponse().setHeader("Set-Cookie", "ignored=1; Secure; Path=/").setHeader("Content-Type", "application/json")
            .setBody("""{"data":{"session_token":"$session","download_url":"${api.urls.downloadUrl(token)}","expires_at":${System.currentTimeMillis() + 600000}}}"""))
        assertEquals(session, api.downloadSession(token, session).session_token)
        val claim = server.takeRequest()
        assertEquals("/v1/public/shares/$token/download-session", claim.path)
        assertEquals(session, claim.getHeader("X-Download-Session"))
        server.enqueue(head())
        val metadata = api.head(token, session)
        val metadataRequest = server.takeRequest()
        assertEquals("/s/$token/download", metadataRequest.path)
        assertEquals(session, metadataRequest.getHeader("X-Download-Session"))
        assertNull(metadataRequest.getHeader("Cookie")); assertNull(metadataRequest.getHeader("Authorization"))
        for ((start, end) in listOf(8 to 11, 12 to 19)) {
            server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes $start-$end/20")
                .setBody(Buffer().write(bytes.copyOfRange(start, end + 1))))
            assertArrayEquals(bytes.copyOfRange(start, end + 1), api.range(token, metadata, start.toLong(), end.toLong(), session))
            val range = server.takeRequest()
            assertEquals("bytes=$start-$end", range.getHeader("Range")); assertEquals(etag, range.getHeader("If-Range"))
            assertEquals(session, range.getHeader("X-Download-Session")); assertNull(range.getHeader("Cookie"))
            assertNull(range.getHeader("Authorization"))
        }
    }

    @Test fun firebaseCloudAndCollectionCapabilitiesStayOnApi() = runBlocking {
        reply("""{"token":"$owner","expires_at":${System.currentTimeMillis() + 600000},"profile":{"id":"$id","name":"Fixture","created_at":1,"firebase_uid":"synthetic-user"}}""")
        assertEquals("synthetic-user", api.firebaseAuth("synthetic-id-token").profile.firebase_uid)
        val login = server.takeRequest()
        assertEquals("/v1/public/auth/firebase", login.path); assertNull(login.getHeader("Authorization"))
        assertTrue(login.body.readUtf8().contains("synthetic-id-token"))
        val file = """{"id":"$id","name":"fixture.bin","size":20,"mime":"application/octet-stream","category":"other","created_at":1,"share":${share()},"download_url":"${api.urls.cloudContentUrl(id)}","preview_url":"${api.urls.cloudContentUrl(id, true)}"}"""
        reply(file)
        assertEquals(server.url("/v1/public/cloud/files/$id/download").toString(), api.saveCloud(owner, id, uploadToken).download_url)
        val saved = server.takeRequest()
        assertEquals("Bearer $owner", saved.getHeader("Authorization")); assertTrue(saved.body.readUtf8().contains(uploadToken))
        reply("""{"files":[$file]}""")
        assertEquals(api.urls.shareUrl(token), api.cloud(owner).files.single().share.url)
        assertEquals("Bearer $owner", server.takeRequest().getHeader("Authorization"))
        server.enqueue(head())
        api.head(token, cloud = CloudAccess(id, owner))
        val privateRead = server.takeRequest()
        assertEquals("/v1/public/cloud/files/$id/download", privateRead.path)
        assertEquals("Bearer $owner", privateRead.getHeader("Authorization")); assertNull(privateRead.getHeader("X-Download-Session"))
        reply("""{"token":"$token","url":"${api.urls.collectionUrl(token)}","name":"Fixture batch","files":[{"id":"$id","name":"fixture.bin","size":20,"mime":"application/octet-stream","share":${share()}}]}""")
        assertEquals(web.url("/c/$token").toString(), api.createCollection(owner, listOf(UploadCapability(id, uploadToken)), "Fixture batch", true, id).url)
        assertEquals("Bearer $owner", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun websocketResumeUsesOnlyApiOriginAndItsRetainedCapability() = runBlocking {
        val partSize = 1024 * 1024L
        val size = partSize + 7
        val tail = bytes.copyOfRange(0, 7)
        val sent = ByteArrayOutputStream()
        server.enqueue(MockResponse().setHeader("Sec-WebSocket-Protocol", "quanta-upload-v1").withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(socket: WebSocket, response: Response) {
                socket.send("""{"type":"ready","offset":$partSize,"size":$size,"part_size":$partSize,"window_bytes":${2 * partSize},"frame_bytes":262144}""")
            }
            override fun onMessage(socket: WebSocket, frame: ByteString) {
                sent.write(frame.toByteArray())
                socket.send("""{"type":"ack","received":${partSize + sent.size()},"committed":$size}""")
            }
            override fun onMessage(socket: WebSocket, text: String) { socket.send("""{"type":"complete","committed":$size}""") }
        }))
        withTimeout(20000) { api.streamUpload(id, uploadToken, size, partSize, { offset -> assertEquals(partSize, offset); ByteArrayInputStream(tail) }, {}, {}) }
        assertArrayEquals(tail, sent.toByteArray())
        val request = server.takeRequest()
        assertEquals("/v1/public/uploads/$id/stream", request.path)
        assertEquals("quanta-upload-v1, bearer.$uploadToken", request.getHeader("Sec-WebSocket-Protocol"))
        assertEquals(api.urls.origin.toString().removeSuffix("/"), request.getHeader("Origin"))
        assertNull(request.getHeader("Authorization")); assertNull(request.getHeader("Cookie"))
    }
}
