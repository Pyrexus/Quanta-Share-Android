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
    private var lastUsefulAt = startedAt

    @Synchronized fun record(bytes: Long) { highestBytes = maxOf(highestBytes, bytes) }

    @Synchronized fun sample(now: Long): Sample? {
        val elapsed = now - sampleAt
        if (elapsed < 250) return null
        val added = (highestBytes - sampleBytes).coerceAtLeast(0)
        val rate = added * 1000.0 / elapsed
        if (added > 0) lastUsefulAt = now
        // A short time-based EMA reacts to network changes without sawtooth part-boundary spikes.
        val weight = 1 - exp(-elapsed / 750.0)
        speed = if (!measured) rate else speed + weight * (rate - speed)
        // Do not display a long artificial tail of 100 B/s, 10 B/s, 1 B/s
        // while a request is awaiting its receipt or reconnecting.
        if (now - lastUsefulAt >= 3_000) speed = 0.0
        measured = true
        sampleAt = now; sampleBytes = highestBytes
        return Sample(highestBytes, speed.roundToLong().coerceAtLeast(0), now, now - lastUsefulAt)
    }

    internal data class Sample(val bytes: Long, val bytesPerSecond: Long, val at: Long, val idleMillis: Long)
}
