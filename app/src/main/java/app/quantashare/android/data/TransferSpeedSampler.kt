package app.quantashare.android.data

import kotlin.math.exp
import kotlin.math.roundToLong

/** Measures useful new bytes over time, including request gaps; retries never count bytes twice. */
internal class TransferSpeedSampler(initialBytes: Long, private val startedAt: Long) {
    private var highestBytes = initialBytes.coerceAtLeast(0)
    private var sampleBytes = highestBytes
    private var sampleAt = startedAt
    private var speed = 0.0
    private var measured = false

    @Synchronized fun record(bytes: Long) { highestBytes = maxOf(highestBytes, bytes) }

    @Synchronized fun sample(now: Long): Sample? {
        val elapsed = now - sampleAt
        if (elapsed < 250) return null
        val rate = (highestBytes - sampleBytes).coerceAtLeast(0) * 1000.0 / elapsed
        // A short time-based EMA reacts to network changes without sawtooth part-boundary spikes.
        val weight = 1 - exp(-elapsed / 750.0)
        speed = if (!measured) rate else speed + weight * (rate - speed)
        measured = true
        sampleAt = now; sampleBytes = highestBytes
        return Sample(highestBytes, speed.roundToLong().coerceAtLeast(0), now)
    }

    internal data class Sample(val bytes: Long, val bytesPerSecond: Long, val at: Long)
}
