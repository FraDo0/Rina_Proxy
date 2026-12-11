package io.github.frado0.rinaproxy.vpn.shaper

import kotlin.math.min

/**
 * 🛡️ High-precision token bucket rate limiter (Token Bucket Rate Limiter)
 *
 *  - 0 means unlimited
 *  - Refill time base: System.nanoTime(), nanosecond precision
 *  - Burst buffer capacity burstCapacity = rate * burstSeconds (default 0.25 seconds)
 */
class TokenBucketLimiter(
    initialRateBytesPerSec: Long = 0L,
    private val burstSeconds: Double = 0.25,
) {
    @Volatile
    var rateBytesPerSec: Double = initialRateBytesPerSec.toDouble()
        private set

    private var tokens: Double = 0.0
    private var lastUpdateNs: Long = System.nanoTime()

    @Synchronized
    fun updateRate(newRateBytesPerSec: Long) {
        rateBytesPerSec = newRateBytesPerSec.toDouble()
        tokens = min(tokens, burstCapacity())
    }

    private fun burstCapacity(): Double {
        if (rateBytesPerSec <= 0) return Double.MAX_VALUE
        return rateBytesPerSec * burstSeconds
    }

    @Synchronized
    fun consumeBlocking(bytes: Int) {
        if (bytes <= 0 || rateBytesPerSec <= 0) return

        while (true) {
            val nowNs = System.nanoTime()
            val elapsedSec = (nowNs - lastUpdateNs) / 1_000_000_000.0
            lastUpdateNs = nowNs

            tokens = min(burstCapacity(), tokens + elapsedSec * rateBytesPerSec)

            if (tokens >= bytes) {
                tokens -= bytes
                return
            }

            val neededTokens = bytes - tokens
            val waitSec = neededTokens / rateBytesPerSec
            val waitMillis = (waitSec * 1000.0).toLong().coerceIn(1L, 100L)
            try {
                Thread.sleep(waitMillis)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    @Synchronized
    fun acquireAvailable(maxBytes: Int): Int {
        if (rateBytesPerSec <= 0) return maxBytes

        val nowNs = System.nanoTime()
        val elapsedSec = (nowNs - lastUpdateNs) / 1_000_000_000.0
        lastUpdateNs = nowNs

        tokens = min(burstCapacity(), tokens + elapsedSec * rateBytesPerSec)

        val allowed = min(maxBytes.toDouble(), tokens).toInt().coerceAtLeast(0)
        tokens -= allowed

        return allowed
    }

    @Synchronized
    fun tryConsume(maxBytes: Int): Boolean {
        if (rateBytesPerSec <= 0) return true
        val allowed = acquireAvailable(maxBytes)
        return allowed >= maxBytes
    }
}
