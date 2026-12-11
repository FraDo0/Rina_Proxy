package io.github.frado0.rinaproxy.vpn

import android.os.SystemClock
import android.util.Log
import io.github.frado0.rinaproxy.data.model.AutoRefreshMode
import io.github.frado0.rinaproxy.vpn.log.LogLevel
import io.github.frado0.rinaproxy.vpn.log.TunnelLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 🔄 Auto network connection recovery and refresh engine (AutoRecoveryEngine)
 *
 * Refresh logic modes:
 *  - OFF: auto refresh disabled
 *  - AGGRESSIVE: refresh the connection when ping stays at 100ms for 2 seconds
 *  - MILD: refresh the connection when ping stays at 200ms for 3 seconds
 *  - SOFT: refresh the connection when ping stays at 300ms or above for 5 seconds
 */
class AutoRecoveryEngine(
    private val scope: CoroutineScope,
    private val engineSupplier: () -> TunnelEngine?,
) {

    private val isRecovering = AtomicBoolean(false)
    private val lastRecoveryTime = AtomicLong(0L)
    @Volatile
    private var highPingStreak = 0

    fun evaluatePingRefresh(pingMs: Long, jitterMs: Long, lossPercent: Float, mode: AutoRefreshMode) {
        if (mode == AutoRefreshMode.OFF || pingMs <= 0) {
            highPingStreak = 0
            return
        }

        val (thresholdMs, requiredDurationSec) = when (mode) {
            AutoRefreshMode.AGGRESSIVE -> 100L to 2
            AutoRefreshMode.MILD -> 200L to 3
            AutoRefreshMode.SOFT -> 300L to 5
            AutoRefreshMode.OFF -> return
        }

        if (pingMs >= thresholdMs) {
            highPingStreak++
            Log.d(TAG, "Ping $pingMs ms >= threshold $thresholdMs ms (streak $highPingStreak/$requiredDurationSec seconds)")
            if (highPingStreak >= requiredDurationSec) {
                highPingStreak = 0
                triggerRecovery(pingMs, jitterMs, lossPercent, mode.name)
            }
        } else {
            highPingStreak = 0
        }
    }

    private fun triggerRecovery(pingMs: Long, jitterMs: Long, lossPercent: Float, modeName: String) {
        val now = SystemClock.elapsedRealtime()
        val elapsedSinceLast = now - lastRecoveryTime.get()

        if (elapsedSinceLast < RECOVERY_COOLDOWN_MS) {
            return
        }

        if (!isRecovering.compareAndSet(false, true)) {
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                Log.i(TAG, "Auto network refresh triggered [$modeName] (Ping: ${pingMs}ms, Jitter: ${jitterMs}ms, Loss: ${lossPercent}%)")
                TunnelLog.service("AUTO_REFRESH_TRIGGERED [$modeName] (${pingMs}ms)", LogLevel.NOTICE)

                val engine = engineSupplier()
                if (engine != null) {
                    engine.recycleStaleSessions()
                    VpnStateHolder.incrementRecoveryCount()
                    TunnelLog.service("AUTO_REFRESH_COMPLETED", LogLevel.SUCCESS)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto recovery refresh error: ${e.message}")
            } finally {
                lastRecoveryTime.set(SystemClock.elapsedRealtime())
                isRecovering.set(false)
            }
        }
    }

    companion object {
        private const val TAG = "AutoRecoveryEngine"
        private const val RECOVERY_COOLDOWN_MS = 15_000L
    }
}
