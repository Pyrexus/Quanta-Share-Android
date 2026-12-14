package app.quantashare.android.ui

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferSpeedSampler
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.transfer.canResume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferCenterTest {
    private val upload = TransferRecord("1", kind = TransferKind.UPLOAD, name = "archive.zip",
        status = TransferStatus.UPLOADING, size = 100, progressBytes = 20)

    @Test fun aStallNeedsThirtySecondsWithoutNewBytesAndClearsAsSoonAsDataMoves() {
        val sampler = TransferSpeedSampler(upload.progressBytes, 0)
        fun stalledAt(now: Long) = upload.copy(idleMillis = checkNotNull(sampler.sample(now)).idleMillis).appearsStalled
        assertFalse(stalledAt(29_750))
        assertTrue(stalledAt(30_000))
        sampler.record(20)
        assertTrue(stalledAt(30_250))
        sampler.record(21)
        assertFalse(stalledAt(30_500))
    }

    @Test fun verificationAndScheduledRetriesAreNotFlaggedAsStalled() {
        val slow = upload.copy(idleMillis = 40_000)
        assertTrue(QueueFilter.ATTENTION.includes(slow))
        assertTrue(slow.copy(kind = TransferKind.DOWNLOAD, status = TransferStatus.DOWNLOADING).appearsStalled)
        assertFalse(slow.copy(status = TransferStatus.VERIFYING).appearsStalled)
        assertFalse(slow.copy(progressBytes = slow.size).appearsStalled)
        assertFalse(slow.copy(errorCode = "UPLOAD_RETRY").appearsStalled)
    }

    @Test fun attentionIncludesResumableFailuresAndInterruptedCleanupButNeverRetriesAnIntegrityFailure() {
        val failed = upload.copy(status = TransferStatus.FAILED, errorCode = "CONNECTION_LOST")
        val paused = upload.copy(status = TransferStatus.PAUSED, errorCode = "CANCEL_UNCONFIRMED")
        assertTrue(QueueFilter.ATTENTION.includes(failed))
        assertTrue(failed.canResume)
        assertFalse(failed.copy(errorCode = "HASH_MISMATCH").canResume)
        assertTrue(QueueFilter.ATTENTION.includes(paused))
        assertEquals("Cleanup pending", paused.statusLabel())
    }

    @Test fun aPendingCloudSaveOrCollectionIsStillPartOfTheQueue() {
        val completed = upload.copy(status = TransferStatus.COMPLETE, cloudProfileId = "cloud", uploadToken = "pending")
        assertTrue(QueueFilter.ACTIVE.includes(completed))
        assertFalse(QueueFilter.FINISHED.includes(completed))
        assertTrue(QueueFilter.FINISHED.includes(completed.copy(cloudSaved = true)))
        val batch = completed.copy(cloudSaved = true, batchId = "batch", error = "Offline")
        assertTrue(QueueFilter.ATTENTION.includes(batch))
        assertTrue(QueueFilter.FINISHED.includes(batch.copy(collectionUrl = "ready", error = null)))
        assertTrue(QueueFilter.FINISHED.includes(upload.copy(status = TransferStatus.CANCELLED)))
    }
}
