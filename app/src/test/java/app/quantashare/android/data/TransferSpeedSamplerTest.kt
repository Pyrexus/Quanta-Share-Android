package app.quantashare.android.data

import org.junit.Assert.*
import org.junit.Test

class TransferSpeedSamplerTest {
    @Test fun samplesWithinAQuarterSecondAndPreservesSpeedAcrossPartBoundaries() {
        val sampler = TransferSpeedSampler(0, 1_000)
        sampler.record(250_000)
        assertNull(sampler.sample(1_249))
        assertEquals(1_000_000L, sampler.sample(1_250)?.bytesPerSecond)
        sampler.record(500_000)
        assertEquals(1_000_000L, sampler.sample(1_500)?.bytesPerSecond)
        sampler.record(750_000)
        assertEquals(1_000_000L, sampler.sample(1_750)?.bytesPerSecond)
    }

    @Test fun idlePeriodsDecaySpeedAndRetriedBytesAreNotCountedAgain() {
        val sampler = TransferSpeedSampler(0, 1_000)
        sampler.record(250_000)
        val first = sampler.sample(1_250)!!
        sampler.record(100_000) // Retrying a partially transmitted part.
        val idle = sampler.sample(1_500)!!
        assertEquals(first.bytes, idle.bytes)
        assertTrue(idle.bytesPerSecond < first.bytesPerSecond)
        sampler.record(250_000)
        assertTrue(sampler.sample(1_750)!!.bytesPerSecond < idle.bytesPerSecond)
        assertTrue(sampler.sample(10_000)!!.bytesPerSecond < 100)
    }

    @Test fun resumedProgressStartsFromItsAcknowledgedOffset() {
        val sampler = TransferSpeedSampler(8_000_000, 1_000)
        sampler.record(8_250_000)
        val sample = sampler.sample(1_250)!!
        assertEquals(8_250_000L, sample.bytes)
        assertEquals(1_000_000L, sample.bytesPerSecond)
    }
    @Test fun waitingForAReceiptDoesNotShowAnArtificialBytesPerSecondTail() {
        val sampler = TransferSpeedSampler(0, 0)
        sampler.record(1_000_000)
        assertEquals(4_000_000L, sampler.sample(250)?.bytesPerSecond)
        assertEquals(0L, sampler.sample(3_250)?.bytesPerSecond)
        sampler.record(1_250_000)
        assertTrue(sampler.sample(3_500)!!.bytesPerSecond > 0)
    }
}
