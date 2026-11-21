package app.quantashare.android

import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.transfer.hex
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in only: real anonymous HTTPS/API/UIDT/Keystore/provider transfer using synthetic bytes. */
@RunWith(AndroidJUnit4::class)
class LiveTransferTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun realNativeUploadAndVerifiedRangeDownload() {
        assumeTrue("Pass -e liveApi true to enable the production smoke test.", InstrumentationRegistry.getArguments().getString("liveApi") == "true")
        val context = compose.activity
        val launchIntent = context.intent
        val graph = (context.application as QuantaApplication).graph
        runBlocking { graph.repository.awaitLoaded(); graph.repository.reset(); graph.repository.preferences { it.copy(theme = AppTheme.LIGHT, protectScreens = false, reduceMotion = true, saveToCloud = false, batchUpload = false) } }
        val root = File(context.filesDir, "qa").apply { mkdirs() }
        File(root, "live-result.json").delete()
        val source = File(root, "quanta-android-validation-${UUID.randomUUID()}.bin")
        val result = File(root, "live-result.json")
        result.writeText("""{"status":"started","name":"${source.name}"}""")
        val payloadMiB = (InstrumentationRegistry.getArguments().getString("liveMiB") ?: "64").toInt()
        require(payloadMiB in 1..4096)
        val size = payloadMiB * 1024L * 1024 + 4099
        // Upload source plus encrypted journal, then downloaded journal plus the
        // verified destination. Account for encryption overhead and OS headroom.
        require(root.usableSpace > 2 * size + 1024L * 1024 * 1024) { "The live fixture needs space for two file copies plus 1 GiB of headroom." }
        val transferTimeout = maxOf(900_000L, payloadMiB * 2_000L).coerceAtMost(7_200_000L)
        val digest = MessageDigest.getInstance("SHA-256")
        source.outputStream().use { output ->
            var offset = 0L
            while (offset < size) {
                val chunk = ByteArray(minOf(64 * 1024L, size - offset).toInt()) { (((offset + it) * 31 + 17) % 251).toByte() }
                output.write(chunk); digest.update(chunk); offset += chunk.size
            }
        }
        val sha = digest.digest().hex()
        val sourceUri = FileProvider.getUriForFile(context, "${context.packageName}.qa.files", source)
        try {
        compose.runOnUiThread { context.startActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, sourceUri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
        compose.waitUntil(15_000) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("incoming.confirm")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("incoming.confirm").performClick()
        val uploadStarted = System.nanoTime()
        compose.waitUntil(transferTimeout) { graph.repository.state.value.records.any { it.kind == TransferKind.UPLOAD && it.status in setOf(TransferStatus.COMPLETE, TransferStatus.FAILED, TransferStatus.PAUSED) } }
        val uploadMillis = (System.nanoTime() - uploadStarted) / 1_000_000
        val uploaded = graph.repository.state.value.records.first { it.kind == TransferKind.UPLOAD }
        check(uploaded.status == TransferStatus.COMPLETE) { "Native upload failed: ${uploaded.errorCode}: ${uploaded.error}" }
        result.writeText("""{"status":"uploaded","name":"${source.name}","file_id":"${checkNotNull(uploaded.fileId)}","upload_id":"${uploaded.uploadId.orEmpty()}"}""")
        compose.waitUntil(30_000) { graph.repository.record(uploaded.id)?.let { !it.saveToCloud && it.uploadToken == null && !graph.cache.exists(it.id) } == true }
        check(uploaded.sha256 == sha)
        check(source.delete()) { "Could not free the generated source before downloading." }
        val token = checkNotNull(uploaded.shareToken)
        val file = runBlocking { graph.api.share(token) }
        val target = File(root, "quanta-android-verified-download.bin").apply { writeBytes(ByteArray(0)) }
        val destination = FileProvider.getUriForFile(context, "${context.packageName}.qa.files", target)
        val downloadStarted = System.nanoTime()
        runBlocking { graph.transfers.download(token, file, destination.toString()) }
        compose.waitUntil(transferTimeout) { graph.repository.state.value.records.any { it.kind == TransferKind.DOWNLOAD && it.status in setOf(TransferStatus.COMPLETE, TransferStatus.FAILED, TransferStatus.PAUSED) } }
        val downloadMillis = (System.nanoTime() - downloadStarted) / 1_000_000
        val downloaded = graph.repository.state.value.records.first { it.kind == TransferKind.DOWNLOAD }
        check(downloaded.status == TransferStatus.COMPLETE) { "Native download failed: ${downloaded.errorCode}: ${downloaded.error}" }
        val downloadedDigest = MessageDigest.getInstance("SHA-256")
        target.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; downloadedDigest.update(buffer, 0, count) }
        }
        check(target.length() == size && downloadedDigest.digest().hex() == sha)
        check(!graph.cache.exists(downloaded.id))
        check(target.delete()) { "Could not clear the verified synthetic download." }
        result.writeText("""{"status":"passed","name":"${source.name}","file_id":"${uploaded.fileId}","upload_id":"${uploaded.uploadId.orEmpty()}","sdk":${Build.VERSION.SDK_INT},"bytes":$size,"sha256":"$sha","upload_parts":${uploaded.nextPart},"upload_ms":$uploadMillis,"download_ms":$downloadMillis,"cloud_saved":false,"bounded_download":true,"private_cache_cleared":true,"scope":"Real synthetic anonymous sharing and download from Android; authenticated Cloud is validated separately."}""")
        } finally {
            source.delete()
            // ActivityScenario matches lifecycle callbacks against its launch intent.
            // MainActivity correctly replaces that intent when accepting a new share.
            compose.runOnUiThread { context.intent = launchIntent }
        }
    }
}
