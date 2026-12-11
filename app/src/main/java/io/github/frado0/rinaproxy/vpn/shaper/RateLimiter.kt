package io.github.frado0.rinaproxy.vpn.shaper

import android.os.SystemClock
import kotlin.math.min

/**
 * 🛡️ Token bucket upload rate limiter (Token Bucket Rate Limiter)
 *
 * Core mechanism:
 * 1. Tokens accumulate at the current limit rate (bytes/sec).
 * 2. Burst allowance: allows tiny very-short bursts (default 32 KB) so small packets or
 *    handshakes are not hard-blocked.
 * 3. Dynamic seamless retuning: the upload rate limitBytesPerSec can be replaced live,
 *    without restarting the tunnel or VPN.
 */
class RateLimiter(
    initialLimitBytesPerSec: Long = DEFAULT_INITIAL_LIMIT_BYTES_PER_SEC,
    private val maxBurstBytes: Long = DEFAULT_BURST_BYTES,
) {

    @Volatile
    var limitBytesPerSec: Long = initialLimitBytesPerSec
        set(value) {
            field = value.coerceAtLeast(MIN_LIMIT_BYTES_PER_SEC)
        }

    private var availableTokens: Double = maxBurstBytes.toDouble()
    private var lastRefillTimeMs: Long = SystemClock.elapsedRealtime()

    @Synchronized
    fun tryConsume(bytes: Int): Boolean {
        refillTokens()
        if (availableTokens >= bytes) {
            availableTokens -= bytes
            return true
        }
        return false
    }

    @Synchronized
    private fun refillTokens() {
        val now = SystemClock.elapsedRealtime()
        val elapsedMs = now - lastRefillTimeMs
        if (elapsedMs > 0) {
            val generatedTokens = (elapsedMs * limitBytesPerSec) / 1000.0
            availableTokens = min(maxBurstBytes.toDouble(), availableTokens + generatedTokens)
            lastRefillTimeMs = now
        }
    }

    companion object {
        const val DEFAULT_INITIAL_LIMIT_BYTES_PER_SEC = 1_024_000L // 1 MB/s
        const val MIN_LIMIT_BYTES_PER_SEC = 64_000L // 64 KB/s
        private const val DEFAULT_BURST_BYTES = 32_768L // 32 KB Burst
    }
}
