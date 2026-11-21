package app.quantashare.android.network

import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class QuantaApiTest {
    private lateinit var server: MockWebServer
    private lateinit var webServer: MockWebServer
    private lateinit var api: QuantaApi
    private lateinit var transport: OkHttpClient
    private val id = UUID.randomUUID().toString()
    private val token = "a".repeat(43)
    private val hash = "b".repeat(64)
    private val etag = "\"$hash-1\""
    @Before fun setUp() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serverCertificates = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientCertificates = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer().apply { useHttps(serverCertificates.sslSocketFactory(), false); start() }
        webServer = MockWebServer().apply { useHttps(serverCertificates.sslSocketFactory(), false); start() }
        transport = OkHttpClient.Builder().sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager).build()
        api = QuantaApi(UrlPolicy(server.url("/").toString(), webServer.url("/").toString()), transport)
    }
    @After fun tearDown() {
        try { assertEquals("Canonical web links must never receive API requests or credentials", 0, webServer.requestCount) }
        finally { server.shutdown(); webServer.shutdown() }
    }
    private fun reply(data: String, status: Int = 200) { server.enqueue(MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody("{\"data\":$data}")) }
    private fun head(size: Long) = MockResponse().setHeader("Content-Length", size).setHeader("ETag", etag).setHeader("Accept-Ranges", "bytes")
    @Test fun persistsLinkControlsInInitializationWithoutChangingStreamingTransport() = runBlocking {
        reply("{\"id\":\"$id\",\"upload_token\":\"$token\",\"part_size\":8388608,\"total_parts\":1,\"upload_transport\":\"websocket\"}", 201)
        assertEquals("websocket", api.initialize("limited.bin", 4, "application/octet-stream", expiresIn = 3600, oneTime = true).upload_transport)
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("3600", body["expires_in"]?.jsonPrimitive?.content)
        assertEquals("true", body["one_time"]?.jsonPrimitive?.content)
        assertTrue(runCatching { api.initialize("bad.bin", 1, "text/plain", expiresIn = 1) }.exceptionOrNull() is IllegalArgumentException)
    }
    @Test fun reservesAnIdempotentOneTimeSessionAndUsesItOnEveryRange() = runBlocking {
        val session = "d".repeat(43)
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setHeader("Set-Cookie", "download=ignored; Secure; Path=/")
            .setBody("{\"data\":{\"session_token\":\"$session\",\"download_url\":\"${api.urls.downloadUrl(token)}\",\"expires_at\":${System.currentTimeMillis() + 600000}}}"))
        assertEquals(session, api.downloadSession(token, session).session_token)
        val claim = server.takeRequest()
        assertEquals("POST", claim.method); assertEquals(session, claim.getHeader("X-Download-Session"))
        server.enqueue(head(4))
        val metadata = api.head(token, session)
        val headRequest = server.takeRequest()
        assertEquals(session, headRequest.getHeader("X-Download-Session")); assertNull(headRequest.getHeader("Cookie"))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes 0-3/4").setBody("data"))
        assertEquals("data", api.range(token, metadata, 0, 3, session).toString(Charsets.UTF_8))
        assertEquals(session, server.takeRequest().getHeader("X-Download-Session"))
    }
    @Test fun privateCloudReadsUseOwnerSessionAndNeverClaimThePublicLink() = runBlocking {
        val owner = CloudAccess(id, "p".repeat(43))
        server.enqueue(head(4))
        val metadata = api.head(token, cloud = owner)
        val request = server.takeRequest()
        assertEquals("/v1/public/cloud/files/$id/download", request.path)
        assertEquals("Bearer ${owner.profileToken}", request.getHeader("Authorization"))
        assertNull(request.getHeader("X-Download-Session"))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes 0-3/4").setBody("data"))
        assertEquals("data", api.range(token, metadata, 0, 3, cloud = owner).toString(Charsets.UTF_8))
        assertEquals(request.path, server.takeRequest().path)
    }
    @Test fun firebaseAndPrivateCloudCapabilitiesStayOnApiWhileSharesRemainCanonical() = runBlocking {
        val ownerToken = "p".repeat(43)
        reply("""{"token":"$ownerToken","expires_at":${System.currentTimeMillis() + 600000},"profile":{"id":"$id","firebase_uid":"fixture-user","name":"Fixture","created_at":1}}""")
        assertEquals("fixture-user", api.firebaseAuth("synthetic-firebase-id-token").profile.firebase_uid)
        val login = server.takeRequest()
        assertEquals("/v1/public/auth/firebase", login.path)
        assertNull(login.getHeader("Authorization"))
        assertEquals("synthetic-firebase-id-token", Json.parseToJsonElement(login.body.readUtf8()).jsonObject["id_token"]?.jsonPrimitive?.content)
        val share = """{"token":"$token","url":"${api.urls.shareUrl(token)}","download_url":"${api.urls.downloadUrl(token)}"}"""
        val file = """{"id":"$id","name":"fixture.bin","size":4,"mime":"application/octet-stream","category":"other","created_at":1,"share":$share,"download_url":"${api.urls.cloudContentUrl(id)}","preview_url":"${api.urls.cloudContentUrl(id, true)}"}"""
        reply(file, 201)
        assertEquals(api.urls.cloudContentUrl(id).toString(), api.saveCloud(ownerToken, id, token).download_url)
        val save = server.takeRequest()
        assertEquals("/v1/public/cloud/files", save.path)
        assertEquals("Bearer $ownerToken", save.getHeader("Authorization"))
        assertEquals(token, Json.parseToJsonElement(save.body.readUtf8()).jsonObject["upload_token"]?.jsonPrimitive?.content)
        reply("""{"files":[$file]}""")
        assertEquals(api.urls.shareUrl(token), api.cloud(ownerToken).files.single().share.url)
        assertEquals("Bearer $ownerToken", server.takeRequest().getHeader("Authorization"))
        reply("""{"files":[${file.replace(api.urls.cloudContentUrl(id).toString(), api.urls.webEndpoint("v1", "public", "cloud", "files", id, "download").toString())}]}""")
        assertTrue(runCatching { api.cloud(ownerToken) }.exceptionOrNull() is ProtocolException)
    }
    @Test fun loadsConfigAndNeverSendsPrivateCredentials() = runBlocking {
        reply("{\"enabled\":true,\"part_size\":8388608,\"public_origin\":\"${api.urls.origin}\"}")
        assertTrue(api.config().enabled)
        val request = server.takeRequest(); assertEquals("/v1/public/config", request.path); assertNull(request.getHeader("Authorization"))
    }
    @Test fun initializesLargeAndArbitraryFormatFilesWithLongSizes() = runBlocking {
        val size = 17_179_869_185L
        reply("{\"id\":\"$id\",\"upload_token\":\"$token\",\"part_size\":8388608,\"total_parts\":2049}", 201)
        assertEquals(2049L, api.initialize("../archive.custom", size, "application/x-custom").total_parts)
        val request = server.takeRequest(); val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals(size.toString(), body["size"]?.jsonPrimitive?.content)
        assertEquals("archive.custom", body["name"]?.jsonPrimitive?.content)
        assertNull(request.getHeader("Authorization"))
    }
    @Test fun streamsByteExactPartsWithOnlyTheirOwnCapabilityAndHash() = runBlocking {
        val bytes = ByteArray(256_017) { (it % 251).toByte() }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        reply("{\"part_number\":0,\"size\":${bytes.size}}")
        var progress = 0L
        api.putPart(id, token, 0, bytes.size.toLong(), digest, { ByteArrayInputStream(bytes) }) { progress = it }
        val request = server.takeRequest()
        assertEquals("Bearer $token", request.getHeader("Authorization")); assertEquals(digest, request.getHeader("X-Part-SHA256"))
        assertArrayEquals(bytes, request.body.readByteArray()); assertEquals(bytes.size.toLong(), progress)
    }
    @Test fun progressingUploadOutlivesTheMetadataDeadline() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 100, uploadIdleMillis = 2_000, uploadReceiptMillis = 2_000))
        val bytes = ByteArray(128 * 1024) { 23 }
        reply("{\"part_number\":0,\"size\":${bytes.size}}")
        var advances = 0
        val started = System.nanoTime()
        timed.putPart(id, token, 0, bytes.size.toLong(), hash, {
            object : ByteArrayInputStream(bytes) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    Thread.sleep(5)
                    return super.read(buffer, offset, minOf(length, 1024))
                }
            }
        }) { advances++ }
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) > 100)
        assertTrue(advances > 1)
        assertArrayEquals(bytes, server.takeRequest().body.readByteArray())
    }
    @Test fun stuckReceiptTimesOutWithoutWaitingForTheMetadataDeadline() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 60_000, uploadIdleMillis = 2_000, uploadReceiptMillis = 200))
        server.enqueue(MockResponse().setHeadersDelay(2, TimeUnit.SECONDS).setBody("{\"data\":{\"part_number\":0,\"size\":3}}"))
        var sent = false
        val failure = runCatching {
            withTimeout(3_000) {
                timed.putPart(id, token, 0, 3, hash, { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }, {}, { sent = true })
            }
        }.exceptionOrNull()
        assertTrue(sent)
        assertTrue(failure is IOException)
        assertFalse(failure is TimeoutCancellationException)
    }
    @Test fun verifiesReceiptHashesWhenTheServerSuppliesThem() = runBlocking {
        reply("{\"part_number\":0,\"size\":3,\"hash\":\"${"c".repeat(64)}\"}")
        val failure = runCatching { api.putPart(id, token, 0, 3, hash, { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }) {} }.exceptionOrNull()
        assertTrue(failure is ProtocolException)
    }
    @Test fun interruptedResponseBodyRemainsARetryableTransportFailure() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 200))
        server.enqueue(MockResponse().setBodyDelay(2, TimeUnit.SECONDS).setBody("{\"data\":{\"enabled\":true,\"part_size\":8388608,\"public_origin\":\"${api.urls.origin}\"}}"))
        val failure = runCatching { timed.config() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertFalse(failure is ProtocolException)
    }
    @Test fun pollsBackgroundVerificationAndChecksPublishedLinkOrigin() = runBlocking {
        reply("{\"state\":\"finalizing\",\"retry_after\":2}", 202)
        assertEquals(2L, (api.complete(id, token) as Completion.Pending).retryAfterSeconds)
        reply("{\"file\":{\"id\":\"$id\",\"name\":\"file.bin\",\"size\":3,\"mime\":\"application/octet-stream\"},\"share\":{\"token\":\"$token\",\"url\":\"${api.urls.shareUrl(token)}\",\"download_url\":\"${api.urls.downloadUrl(token)}\"}}")
        assertTrue(api.complete(id, token) is Completion.Published)
        repeat(2) { assertEquals("/v1/public/uploads/$id/complete", server.takeRequest().path) }
        reply("{\"file\":{\"id\":\"$id\",\"name\":\"file\",\"size\":3,\"mime\":\"text/plain\"},\"share\":{\"token\":\"$token\",\"url\":\"https://evil.test/s/$token\",\"download_url\":\"https://evil.test/file\"}}")
        assertTrue(runCatching { api.complete(id, token) }.exceptionOrNull() is ProtocolException)
    }
    @Test fun acceptsChunkedRangesAndRejectsMissingOrExcessBytes() = runBlocking {
        // MockWebServer's HTTP/2 handler sends literal HTTP/1 chunk framing as data.
        server.protocols = listOf(okhttp3.Protocol.HTTP_1_1)
        val metadata = DownloadMetadata(20, etag, hash)
        fun chunked(bytes: ByteArray) = MockResponse().setResponseCode(206)
            .setHeader("ETag", etag).setHeader("Content-Range", "bytes 4-7/20")
            .setChunkedBody(Buffer().write(bytes), 2)
        val bytes = byteArrayOf(3, 7, 9, 11)
        server.enqueue(chunked(bytes))
        assertArrayEquals(bytes, api.range(token, metadata, 4, 7))
        assertEquals("identity", server.takeRequest().getHeader("Accept-Encoding"))
        for (invalid in listOf(bytes.copyOf(3), bytes + 13.toByte())) {
            server.enqueue(chunked(invalid))
            assertTrue(runCatching { api.range(token, metadata, 4, 7) }.exceptionOrNull() is IOException)
        }
    }
    @Test fun acceptsOnlyExactRangesAndStrongUnchangedFileIdentity() = runBlocking {
        server.enqueue(head(20))
        val metadata = api.head(token); assertEquals(hash, metadata.sha256)
        val bytes = byteArrayOf(3, 7, 9, 11)
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes 4-7/20").setBody(Buffer().write(bytes)))
        assertArrayEquals(bytes, api.range(token, metadata, 4, 7))
        server.takeRequest(); val request = server.takeRequest()
        assertEquals("bytes=4-7", request.getHeader("Range")); assertEquals(etag, request.getHeader("If-Range")); assertNull(request.getHeader("Authorization"))
        for (response in listOf(
            MockResponse().setResponseCode(200).setHeader("ETag", etag).setBody("oops"),
            MockResponse().setResponseCode(206).setHeader("ETag", "\"changed\"").setHeader("Content-Range", "bytes 4-7/20").setBody("oops"),
            MockResponse().setResponseCode(206).setHeader("ETag", etag).setHeader("Content-Range", "bytes 5-8/20").setBody("oops"),
        )) { server.enqueue(response); assertTrue(runCatching { api.range(token, metadata, 4, 7) }.exceptionOrNull() is ProtocolException) }
    }
    @Test fun progressingDownloadOutlivesTheMetadataDeadline() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 100, downloadIdleMillis = 2_000))
        val bytes = ByteArray(32 * 1024) { (it % 251).toByte() }
        val metadata = DownloadMetadata(bytes.size.toLong(), etag, hash)
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag)
            .setHeader("Content-Range", "bytes 0-${bytes.lastIndex}/${bytes.size}")
            .setBody(Buffer().write(bytes)).throttleBody(1024, 15, TimeUnit.MILLISECONDS))
        val started = System.nanoTime()
        assertArrayEquals(bytes, timed.range(token, metadata, 0, bytes.lastIndex.toLong()))
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) > 100)
    }
    @Test fun stalledDownloadHasAnIdleDeadlineAndRemainsRetryable() = runBlocking {
        val timed = QuantaApi(api.urls, transport, ApiTimeouts(metadataCallMillis = 60_000, downloadIdleMillis = 200))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag)
            .setHeader("Content-Range", "bytes 0-3/4").setBody("data").setBodyDelay(2, TimeUnit.SECONDS))
        val failure = runCatching { withTimeout(3_000) { timed.range(token, DownloadMetadata(4, etag, hash), 0, 3) } }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertFalse(failure is ProtocolException)
        assertFalse(failure is TimeoutCancellationException)
    }
    @Test fun validatesRangesAcrossTwoGiBAndAtTheEndOfThreePointFiveGiB() = runBlocking {
        val size = 3_758_096_384L
        val metadata = DownloadMetadata(size, etag, hash)
        for (start in listOf(2_147_483_646L, 2_147_483_648L, size - 4)) {
            val end = start + 3
            val bytes = ByteArray(4) { ((start + it) % 251).toByte() }
            server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", etag)
                .setHeader("Content-Range", "bytes $start-$end/$size").setBody(Buffer().write(bytes)))
            assertArrayEquals(bytes, api.range(token, metadata, start, end))
            assertEquals("bytes=$start-$end", server.takeRequest().getHeader("Range"))
        }
    }
    @Test fun rejectsRedirectsWithoutForwardingUploadCapabilities() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://evil.test/steal"))
        val error = runCatching { api.uploadState(id, token) }.exceptionOrNull()
        assertTrue(error is ApiException); assertEquals(1, server.requestCount)
    }
    @Test fun rejectsOversizedMalformedAndInconsistentResponses() = runBlocking {
        server.enqueue(MockResponse().setBody("x".repeat(256 * 1024 + 1)))
        assertTrue(runCatching { api.config() }.exceptionOrNull() is ProtocolException)
        server.enqueue(MockResponse().setBody("{broken"))
        assertTrue(runCatching { api.config() }.exceptionOrNull() is ProtocolException)
        reply("{\"id\":\"$id\",\"upload_token\":\"$token\",\"part_size\":0,\"total_parts\":0}", 201)
        assertTrue(runCatching { api.initialize("zero.bin", 0, "application/octet-stream") }.exceptionOrNull() is ProtocolException)
    }
    @Test fun hidesRawBackendErrorsAndRespectsRetryAfter() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", 60).setBody("{\"error\":{\"code\":\"RATE_LIMITED\",\"message\":\"secret provider trace and credential\"}}"))
        val error = runCatching { api.config() }.exceptionOrNull() as ApiException
        assertEquals(60L, error.retryAfterSeconds); assertFalse(error.message!!.contains("secret"))
    }
    @Test fun doesNotTrustAnUnconfiguredTlsCertificate() = runBlocking {
        val untrusted = QuantaApi(api.urls)
        assertTrue(runCatching { untrusted.config() }.exceptionOrNull() is IOException)
    }
    @Test fun createsAndUpdatesProfileWithOnlyItsOwnRecoveryCapability() = runBlocking {
        reply("""{"token":"$token","profile":{"id":"$id","name":"","created_at":1}}""", 201)
        assertEquals(token, api.createProfile().token)
        assertNull(server.takeRequest().getHeader("Authorization"))
        reply("""{"id":"$id","name":"Ayush","created_at":1}""")
        assertEquals("Ayush", api.updateProfile(token, " Ayush ").name)
        val update = server.takeRequest()
        assertEquals("Bearer $token", update.getHeader("Authorization")); assertEquals("PATCH", update.method)
        assertEquals("Ayush", Json.parseToJsonElement(update.body.readUtf8()).jsonObject["name"]?.jsonPrimitive?.content)
        reply("""{"id":"$id","upload_token":"$token","part_size":8388608,"total_parts":1}""", 201)
        api.initialize("image.png", 5, "image/png", token, anonymous = false)
        val upload = server.takeRequest()
        val body = Json.parseToJsonElement(upload.body.readUtf8()).jsonObject
        assertEquals(token, body["profile_token"]?.jsonPrimitive?.content)
        assertEquals("false", body["anonymous"]?.jsonPrimitive?.content)
        assertNull(upload.getHeader("Authorization"))
    }
    @Test fun validatesCollectionLinksAndUsesReplayIdentityWithoutSharingRecoveryKey() = runBlocking {
        val short = "q".repeat(22)
        val share = """{"token":"$token","url":"${api.urls.shareUrl(token)}","short_url":"${api.urls.shareUrl(short)}","download_url":"${api.urls.downloadUrl(token)}","preview_url":"${api.urls.previewUrl(token)}"}"""
        reply("""{"token":"$token","url":"${api.urls.collectionUrl(token)}","short_url":"${api.urls.collectionUrl(short)}","name":"Trip","sender_name":"Ayush","files":[{"id":"$id","name":"image.png","size":5,"mime":"image/png","share":$share}]}""")
        val value = api.createCollection(token, listOf(UploadCapability(id, token)), "Trip", false, id)
        assertEquals(api.urls.collectionUrl(short), value.short_url)
        val request = server.takeRequest()
        assertEquals("Bearer $token", request.getHeader("Authorization"))
        assertEquals(id, Json.parseToJsonElement(request.body.readUtf8()).jsonObject["request_id"]?.jsonPrimitive?.content)
        reply("""{"token":"$short","url":"${api.urls.collectionUrl(short)}","name":"Trip","files":[{"name":"image.png","size":5,"mime":"image/png","share":$share}]}""")
        assertEquals(short, api.collection(short).token)
        assertNull(server.takeRequest().getHeader("Authorization"))
        reply("""{"token":"$token","url":"${api.urls.collectionUrl(token)}","short_url":"https://evil.test/c/$short","name":"Trip","files":[]}""")
        assertTrue(runCatching { api.collection(token) }.exceptionOrNull() is ProtocolException)
    }
    @Test fun cancellingARequestCancelsItsSocketPromptly() = runBlocking {
        server.enqueue(MockResponse().setBodyDelay(2, TimeUnit.SECONDS).setBody("{\"data\":{}}"))
        assertTrue(runCatching { withTimeout(500) { api.config() } }.exceptionOrNull() is TimeoutCancellationException)
    }
    @Test fun retriesOnlyTransientReplaySafeFailuresAndStopsAtThreeAttempts() = runTest {
        var attempts = 0
        val failure = runCatching { replaySafe<Unit> { attempts++; throw ApiException("UNAVAILABLE", 503) } }.exceptionOrNull()
        assertTrue(failure is ApiException); assertEquals(3, attempts)
        attempts = 0
        runCatching { replaySafe<Unit> { attempts++; throw ApiException("CONTENT_BLOCKED", 451) } }
        assertEquals(1, attempts)
        attempts = 0
        runCatching { replaySafe<Unit> { attempts++; throw ApiException("RATE_LIMITED", 429, 60) } }
        assertEquals(1, attempts)
    }
}
