package io.github.frado0.rinaproxy.vpn.shaper

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

/**
 * 🛡️ Adaptive upload control algorithm (Adaptive Upload Controller)
 *
 * Algorithm logic:
 *  - Computes queue delay: QueueDelay = LoadedRTT - BaselineRTT
 *  - Threshold rules:
 *     - QueueDelay > 200ms: after 3 consecutive samples, lower the limit by 20% (×0.80)
 *     - QueueDelay > 100ms: after 3 consecutive samples, lower the limit by 10% (×0.90)
 *     - QueueDelay > 60ms:  after 4 consecutive samples, lower the limit by 5%  (×0.95)
 *     - QueueDelay < 30ms:  after 15 stable samples, raise the limit by 5%  (×1.05)
 *  - Absolute bounds: never exceeds the user-configuredMaximum ceiling and never drops
 *    below the adaptiveMinimum floor.
 */
class UploadController(
    initialLimitBytesPerSec: Long = DEFAULT_INITIAL_LIMIT_BYTES_PER_SEC,
    private val targetQueueDelayMs: Long = 30L,
) {

    @Volatile
    var currentUploadLimitBytesPerSec: Long = initialLimitBytesPerSec
        private set

    private var highDelayCount = 0
    private var lowDelayCount = 0
    private val lastAdjustmentTimeMs = AtomicLong(0L)

    fun evaluate(
        baselineRttMs: Long,
        loadedRttMs: Long,
        configuredMaximumBytes: Long,
        adaptiveMinimumBytes: Long = DEFAULT_MIN_LIMIT_BYTES_PER_SEC,
    ): Long {
        val ceiling = if (configuredMaximumBytes <= 0) Long.MAX_VALUE else configuredMaximumBytes
        val floor = min(adaptiveMinimumBytes, ceiling)

        if (currentUploadLimitBytesPerSec > ceiling) {
            currentUploadLimitBytesPerSec = ceiling
        } else if (currentUploadLimitBytesPerSec < floor) {
            currentUploadLimitBytesPerSec = floor
        }

        if (baselineRttMs <= 0 || loadedRttMs <= 0) {
            return currentUploadLimitBytesPerSec
        }

        val queueDelay = max(0L, loadedRttMs - baselineRttMs)
        val now = SystemClock.elapsedRealtime()

        if (now - lastAdjustmentTimeMs.get() < ADJUSTMENT_COOLDOWN_MS) {
            return currentUploadLimitBytesPerSec
        }

        var newLimit = currentUploadLimitBytesPerSec.toDouble()
        var adjusted = false

        when {
            queueDelay > 200 -> {
                highDelayCount++
                lowDelayCount = 0
                if (highDelayCount >= 3) {
                    newLimit *= 0.80
                    highDelayCount = 0
                    adjusted = true
                }
            }

            queueDelay > 100 -> {
                highDelayCount++
                lowDelayCount = 0
                if (highDelayCount >= 3) {
                    newLimit *= 0.90
                    highDelayCount = 0
                    adjusted = true
                }
            }

            queueDelay > 60 -> {
                highDelayCount++
                lowDelayCount = 0
                if (highDelayCount >= 4) {
                    newLimit *= 0.95
                    highDelayCount = 0
                    adjusted = true
                }
            }

            queueDelay < targetQueueDelayMs -> {
                lowDelayCount++
                highDelayCount = 0
                if (lowDelayCount >= 15) {
                    newLimit *= 1.05
                    lowDelayCount = 0
                    adjusted = true
                }
            }

            else -> {
                highDelayCount = 0
                lowDelayCount = 0
            }
        }

        if (adjusted) {
            val clamped = max(floor.toDouble(), min(newLimit, ceiling.toDouble())).toLong()
            if (clamped != currentUploadLimitBytesPerSec) {
                Log.i(TAG, "Adaptive upload limit adjustment: ${currentUploadLimitBytesPerSec / 1024} KB/s -> ${clamped / 1024} KB/s (QueueDelay: ${queueDelay}ms)")
                currentUploadLimitBytesPerSec = clamped
                lastAdjustmentTimeMs.set(now)
            }
        }

        return currentUploadLimitBytesPerSec
    }

    companion object {
        private const val TAG = "UploadController"
        private const val ADJUSTMENT_COOLDOWN_MS = 1500L
        const val DEFAULT_INITIAL_LIMIT_BYTES_PER_SEC = 716_800L // 700 KB/s
        const val DEFAULT_MIN_LIMIT_BYTES_PER_SEC = 131_072L // 128 KB/s
    }
}
