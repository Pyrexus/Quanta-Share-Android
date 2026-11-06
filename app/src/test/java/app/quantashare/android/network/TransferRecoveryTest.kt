package app.quantashare.android.network

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferRecoveryTest {
    @Test fun recoversAcrossRepeatedMobileDisconnectsAndPassesReconciliationFlag() = runTest {
        var calls = 0
        val modes = mutableListOf<Boolean>()
        val result = recoverTransfer(elapsedMillis = { testScheduler.currentTime }) { retrying ->
            modes += retrying
            if (++calls <= 5) throw IOException("Disconnected")
            "confirmed"
        }
        assertEquals("confirmed", result)
        assertEquals(listOf(false, true, true, true, true, true), modes)
        assertEquals(31_000L, testScheduler.currentTime)
    }

    @Test fun honorsServerCooldownsAndStopsAnExtendedOutage() = runTest {
        var attempts = 0
        val start = testScheduler.currentTime
        val failure = runCatching {
            recoverTransfer<Unit>(elapsedMillis = { testScheduler.currentTime }) {
                attempts++
                throw ApiException("ACCOUNT_COOLDOWN", 503, 60)
            }
        }.exceptionOrNull()
        assertTrue(failure is ApiException)
        assertEquals(21, attempts)
        assertEquals(20 * 60_000L, testScheduler.currentTime - start)
    }

    @Test fun cancellationDuringRecoveryNeverStartsAnotherRequest() = runTest {
        var attempts = 0
        val transfer = async {
            recoverTransfer<Unit> { attempts++; throw IOException("Disconnected") }
        }
        runCurrent()
        transfer.cancel()
        assertTrue(runCatching { transfer.await() }.exceptionOrNull() is CancellationException)
        assertEquals(1, attempts)
    }

    @Test fun integrityAndAuthorizationFailuresAreNeverRetried() = runTest {
        for (error in listOf(ProtocolException(), ApiException("HASH_MISMATCH", 502), ApiException("UNAUTHORIZED", 401))) {
            var attempts = 0
            val caught = runCatching { recoverTransfer<Unit> { attempts++; throw error } }.exceptionOrNull()
            assertSame(error, caught)
            assertEquals(1, attempts)
        }
    }
}
