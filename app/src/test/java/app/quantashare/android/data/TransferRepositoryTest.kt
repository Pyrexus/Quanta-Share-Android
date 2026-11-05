package app.quantashare.android.data

import app.quantashare.android.security.VaultCipher
import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TransferRepositoryTest {
    private fun cipher(): VaultCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return VaultCipher { key }
    }
    @Test fun persistsCapabilitiesEncryptedAndRestoresInterruptedTransfers() = runBlocking {
        val root = Files.createTempDirectory("quanta-history").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher, scope)
            val id = UUID.randomUUID().toString()
            repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "secret.pdf", status = TransferStatus.UPLOADING, uploadToken = "private-capability", epoch = 7)))
            assertFalse(File(root, "history.vault").readBytes().toString(Charsets.UTF_8).contains("private-capability"))
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertEquals(TransferStatus.PAUSED, restored.record(id)?.status); assertEquals(7L, restored.record(id)?.epoch)
            assertEquals("private-capability", restored.record(id)?.uploadToken)
        } finally { scope.cancel() }
    }
    @Test fun staleWorkersCannotChangeANewerEpochAndDiskFailuresNeverPublishState() = runBlocking {
        val root = Files.createTempDirectory("quanta-history").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher(), scope)
            val id = UUID.randomUUID().toString()
            repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "a", epoch = 1)))
            repository.update(id, 1) { it.copy(epoch = 2, status = TransferStatus.PAUSED) }
            assertNull(repository.update(id, 1) { it.copy(status = TransferStatus.COMPLETE) })
            repository.progress(id, 1, 99); assertEquals(0L, repository.record(id)?.progressBytes)
            val path = File(root, "history.vault"); assertTrue(path.delete()); assertTrue(path.mkdir())
            assertTrue(runCatching { repository.preferences { it.copy(theme = AppTheme.OLED) } }.isFailure)
            assertEquals(AppTheme.SYSTEM, repository.state.value.preferences.theme)
        } finally { scope.cancel() }
    }
    @Test fun refusesToOverwriteCorruptHistoryUntilExplicitReset() = runBlocking {
        val root = Files.createTempDirectory("quanta-history").toFile()
        File(root, "history.vault").writeText("broken")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher(), scope); repository.awaitLoaded()
            assertNotNull(repository.error.value)
            assertTrue(runCatching { repository.add(listOf(TransferRecord(UUID.randomUUID().toString(), kind = TransferKind.UPLOAD, name = "a"))) }.isFailure)
            assertEquals("broken", File(root, "history.vault").readText())
            repository.reset(); assertNull(repository.error.value)
        } finally { scope.cancel() }
    }
}
