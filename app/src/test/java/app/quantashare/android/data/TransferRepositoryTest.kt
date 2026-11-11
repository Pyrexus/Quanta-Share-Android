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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class TransferRepositoryTest {
    @Test fun freshPreferencesPermitAnonymousSharing() {
        assertFalse(Preferences().saveToCloud)
    }
    @Test fun removingTheSignedIdentityAlsoDisablesCloudSavingAcrossRestart() = runBlocking {
        val root = Files.createTempDirectory("quanta-sign-out").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher, scope)
            repository.cloudIdentity(CloudIdentity("s".repeat(43), "owner", "Signed name", firebaseUid = "user", expiresAt = Long.MAX_VALUE))
            repository.preferences { it.copy(saveToCloud = true, wifiOnly = true) }
            repository.cloudIdentity(null)
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertNull(restored.state.value.cloudIdentity)
            assertFalse(restored.state.value.preferences.saveToCloud)
            assertEquals("", restored.state.value.preferences.displayName)
            assertTrue(restored.state.value.preferences.wifiOnly)
        } finally { scope.cancel() }
    }
    @Test fun legacySignedInCloudDefaultAndExplicitNewChoicesRemainStable() = runBlocking {
        val root = Files.createTempDirectory("quanta-cloud-default").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val identity = CloudIdentity("s".repeat(43), "owner", firebaseUid = "user", expiresAt = Long.MAX_VALUE)
            val legacy = Json.encodeToString(AppState(cloudIdentity = identity)).replace("\"saveToCloud\":false", "\"legacyCloudPreference\":true")
            File(root, "history.vault").writeBytes(cipher.encrypt(legacy.toByteArray(Charsets.UTF_8), "quanta:history:v1"))
            val repository = TransferRepository(root, cipher, scope); repository.awaitLoaded()
            assertTrue(repository.state.value.preferences.saveToCloud)
            repository.preferences { it.copy(saveToCloud = false) }
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertFalse(restored.state.value.preferences.saveToCloud)
        } finally { scope.cancel() }
    }
    private fun cipher(): VaultCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return VaultCipher { key }
    }
    @Test fun keepsLocalPreviewHintsAndProfileOwnersEncryptedAcrossRestarts() = runBlocking {
        val root = Files.createTempDirectory("quanta-local-preview").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher, scope)
            val id = UUID.randomUUID().toString()
            val identity = CloudIdentity("r".repeat(43), UUID.randomUUID().toString(), "Ayush")
            repository.cloudIdentity(identity)
            repository.preserveLegacyToken(identity.token)
            repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "photo.png", status = TransferStatus.COMPLETE,
                shareToken = "long".repeat(10), shortUrl = "https://files.example/s/aB39Zx07", localUri = "content://private/photo", fileId = "cloud-file")))
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertEquals(identity.id, restored.record(id)?.cloudProfileId)
            assertEquals(identity.token, restored.state.value.legacyCloudToken)
            assertEquals("content://private/photo", restored.localSource("aB39Zx07"))
            assertEquals("content://private/photo", restored.localSource("changed-link", "cloud-file"))
            assertNull(restored.localSource("unrelated-link"))
            assertFalse(File(root, "history.vault").readBytes().toString(Charsets.UTF_8).contains("content://private/photo"))
        } finally { scope.cancel() }
    }
    @Test fun verifiedLegacyMigrationRebindsOnlyItsOwnerAndRetiresTheKeyAtomically() = runBlocking {
        val root = Files.createTempDirectory("quanta-account-migration").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher, scope)
            val legacy = CloudIdentity("r".repeat(43), "legacy-owner")
            repository.cloudIdentity(legacy)
            repository.preserveLegacyToken(legacy.token)
            val own = TransferRecord(UUID.randomUUID().toString(), kind = TransferKind.UPLOAD, name = "own", cloudProfileId = legacy.id)
            val other = TransferRecord(UUID.randomUUID().toString(), kind = TransferKind.UPLOAD, name = "other", cloudProfileId = "another-account")
            repository.add(listOf(own, other))
            val signed = CloudIdentity("s".repeat(43), "verified-owner", "Google name", firebaseUid = "verified-uid", expiresAt = Long.MAX_VALUE)
            repository.cloudIdentity(signed, legacyOwnerId = legacy.id)
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertEquals(signed, restored.state.value.cloudIdentity)
            assertNull(restored.state.value.legacyCloudToken)
            assertEquals(signed.name, restored.state.value.preferences.displayName)
            assertEquals(signed.id, restored.record(own.id)?.cloudProfileId)
            assertEquals("another-account", restored.record(other.id)?.cloudProfileId)
        } finally { scope.cancel() }
    }
    @Test fun preservesEncryptedCloudIdentityWhenClearingOnlyDeviceHistory() = runBlocking {
        val root = Files.createTempDirectory("quanta-cloud-identity").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher, scope)
            val identity = CloudIdentity("r".repeat(43), UUID.randomUUID().toString(), "Ayush")
            repository.cloudIdentity(identity)
            assertFalse(File(root, "history.vault").readBytes().toString(Charsets.UTF_8).contains(identity.token))
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertEquals(identity, restored.state.value.cloudIdentity)
            restored.reset(keepPreferences = true)
            assertEquals(identity, restored.state.value.cloudIdentity)
        } finally { scope.cancel() }
    }
    @Test fun profileEditsPreserveRotatedCredentialsAndCannotReviveOrModifyAnotherAccount() = runBlocking {
        val root = Files.createTempDirectory("quanta-profile-edit").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = TransferRepository(root, cipher(), scope)
            val initial = CloudIdentity("old-token", "profile", "Initial", "uid", expiresAt = 100)
            repository.cloudIdentity(initial)
            val refreshed = initial.copy(token = "rotated-token", expiresAt = 500, photoUrl = "https://example.com/avatar")
            repository.cloudIdentity(refreshed)
            assertEquals(refreshed.copy(name = "Edited"), repository.updateCloudName(initial.id, "uid", "Edited"))
            assertEquals("Edited", repository.state.value.preferences.displayName)
            val other = CloudIdentity("other-token", "other-profile", "Other", "other-uid")
            repository.cloudIdentity(other)
            assertNull(repository.updateCloudName(initial.id, "uid", "Late response"))
            assertEquals(other, repository.state.value.cloudIdentity)
            repository.cloudIdentity(null)
            assertNull(repository.updateCloudName(other.id, "other-uid", "Late response"))
            assertNull(repository.state.value.cloudIdentity)
        } finally { scope.cancel() }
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
    @Test fun interruptedCancellationRestoresARetryableStateWithoutLosingTheCapability() = runBlocking {
        val root = Files.createTempDirectory("quanta-cancellation").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val id = UUID.randomUUID().toString()
            val repository = TransferRepository(root, cipher, scope)
            repository.add(listOf(TransferRecord(id, kind = TransferKind.UPLOAD, name = "pending.bin", epoch = 8,
                status = TransferStatus.CANCELLING, uploadToken = "retained-upload-capability")))
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertEquals(TransferStatus.PAUSED, restored.record(id)?.status)
            assertEquals("CANCEL_UNCONFIRMED", restored.record(id)?.errorCode)
            assertEquals("retained-upload-capability", restored.record(id)?.uploadToken)
            assertEquals(8L, restored.record(id)?.epoch)
        } finally { scope.cancel() }
    }
    @Test fun fullHistoryReopensWithEncryptionOverheadAndRejectsAdditionalEntries() = runBlocking {
        val root = Files.createTempDirectory("quanta-full-history").toFile(); val cipher = cipher()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val limit = 32 * 1024 * 1024
            val initial = TransferRecord(UUID.randomUUID().toString(), kind = TransferKind.UPLOAD, name = "", createdAt = 0)
            val overhead = Json.encodeToString(AppState(records = listOf(initial))).toByteArray(Charsets.UTF_8).size
            val record = initial.copy(name = "x".repeat(limit - overhead))
            val repository = TransferRepository(root, cipher, scope)
            repository.add(listOf(record))
            assertEquals(limit.toLong() + VaultCipher.SEALED_OVERHEAD_BYTES, File(root, "history.vault").length())
            val restored = TransferRepository(root, cipher, scope); restored.awaitLoaded()
            assertNull(restored.error.value)
            assertEquals(record.name.length, restored.record(record.id)?.name?.length)
            assertTrue(runCatching { restored.add(listOf(initial.copy(id = UUID.randomUUID().toString(), name = "another"))) }.isFailure)
            assertEquals(1, restored.state.value.records.size)
        } finally { scope.cancel() }
    }
}
