package app.quantashare.android

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UrlPolicy
import app.quantashare.android.ui.QuantaViewModel
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real ViewModel refresh with synthetic HTTPS publication; no production capabilities are used. */
@RunWith(AndroidJUnit4::class)
class PublicationRetryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun anonymousBatchCanRetryPublicationAfterTheConnectionReturns() {
        val graph = (compose.activity.application as QuantaApplication).graph
        lateinit var model: QuantaViewModel
        compose.runOnUiThread { model = ViewModelProvider(compose.activity)[QuantaViewModel::class.java] }
        runBlocking { graph.repository.awaitLoaded(); graph.repository.reset() }
        graph.accounts.clearSession()
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serverCertificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val clientCertificates = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        val server = MockWebServer().apply { useHttps(serverCertificates.sslSocketFactory(), false); start() }
        val api = QuantaApi(UrlPolicy(server.url("/").toString()), OkHttpClient.Builder().sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager).build())
        val calls = AtomicInteger()
        val collectionUrl = api.urls.collectionUrl("abcd1234")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path != "/v1/public/collections") return MockResponse().setResponseCode(404)
                return if (calls.incrementAndGet() == 1) MockResponse().setResponseCode(503).setBody("{\"error\":{\"code\":\"UPSTREAM_ERROR\"}}")
                else MockResponse().setHeader("Content-Type", "application/json").setBody("{\"data\":{\"token\":\"abcd1234\",\"url\":\"$collectionUrl\",\"name\":\"Fixture batch\",\"files\":[]}}")
            }
        }
        val field = AppGraph::class.java.getDeclaredField("api").apply { isAccessible = true }
        val previousApi = graph.api
        try {
            field.set(graph, api)
            val batchId = UUID.randomUUID().toString()
            val identity = CloudIdentity("a".repeat(43), UUID.randomUUID().toString())
            val rows = (1..2).map { index -> TransferRecord(UUID.randomUUID().toString(), kind = TransferKind.UPLOAD, name = "fixture-$index.bin", size = 7,
                status = TransferStatus.COMPLETE, saveToCloud = false, batchId = batchId, cloudProfileId = identity.id,
                uploadId = UUID.randomUUID().toString(), uploadToken = "u".repeat(43)) }
            runBlocking { graph.repository.cloudIdentity(identity); graph.repository.add(rows) }
            compose.runOnUiThread { model.refreshCloud() }
            compose.waitUntil(20_000) { calls.get() == 1 && graph.repository.record(rows[0].id)?.error != null }
            assertEquals(null, graph.repository.record(rows[0].id)?.collectionUrl)
            compose.runOnUiThread { model.refreshCloud() }
            compose.waitUntil(20_000) { rows.all { row -> graph.repository.record(row.id)?.let { it.collectionUrl == collectionUrl && it.uploadToken == null } == true } }
            assertEquals(2, calls.get())
            assertEquals(collectionUrl, graph.repository.record(rows[1].id)?.collectionUrl)
            assertEquals(null, graph.repository.record(rows[0].id)?.uploadToken)
            assertFalse(model.ui.value.authSignedIn)
        } finally {
            runBlocking { graph.repository.reset() }
            compose.runOnUiThread { model.refreshCloud() }
            field.set(graph, previousApi)
            server.shutdown()
        }
    }
}
