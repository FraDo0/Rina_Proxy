package io.github.frado0.rinaproxy.vpn.shaper

import android.util.Log
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.LimitMode
import io.github.frado0.rinaproxy.vpn.TunWriter
import io.github.frado0.rinaproxy.vpn.VpnStateHolder
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * 🛡️ Traffic control and adaptive upload protection system (Traffic Control & Adaptive Protection)
 *
 * 1. Supports three modes: Adaptive (adaptive ceiling), Manual (static upload/download limits)
 *    and Unlimited (no limits).
 * 2. Data plane: packets dequeued toward the TUN are transmitted through a DRR fair queue and
 *    TokenBucketLimiter rate limiting.
 * 3. Live status updates: pushes the currently effective upload cap, queue delay, baseline ping
 *    and similar info to the UI.
 */
class AdaptiveUploadProtection(
    private val scope: CoroutineScope,
    private val tunWriter: TunWriter,
) {

    val speedLimitController = SpeedLimitController()
    private val flowScheduler = FlowScheduler()

    private var transmitterJob: Job? = null
    private val isRunning = AtomicBoolean(false)

    @Volatile
    var enabled: Boolean = true

    fun start() {
        if (isRunning.compareAndSet(false, true)) {
            flowScheduler.clear()
            transmitterJob = scope.launch(Dispatchers.IO) {
                transmitLoop()
            }
        }
    }

    fun stop() {
        if (isRunning.compareAndSet(true, false)) {
            transmitterJob?.cancel()
            transmitterJob = null
            flowScheduler.clear()
        }
    }

    /** Handles outbound IP packets with DRR fair scheduling and rate limiting. Returns true to pass through when no queuing is needed or protection is off */
    fun handleOutboundPacket(key: SessionKey, packet: ByteArray, length: Int): Boolean {
        if (!enabled || !isRunning.get()) {
            return true
        }

        val accepted = flowScheduler.enqueue(key, packet, length)
        if (!accepted) {
            Log.w(TAG, "Buffer queue full, dropping 1 packet (Session: $key)")
        }
        return false
    }

    /** Receives RTT samples from LatencyMonitor periodically, driving adaptive speed control and rate changes */
    fun updateLatencySample(baselineRttMs: Long, loadedRttMs: Long, settings: AppSettings) {
        enabled = settings.uploadProtectionEnabled && settings.limitMode != LimitMode.UNLIMITED

        val state = speedLimitController.applySettingsAndSample(
            baselineRttMs = baselineRttMs,
            loadedRttMs = loadedRttMs,
            settings = settings,
        )

        val queueDelay = if (baselineRttMs > 0 && loadedRttMs > 0) max(0L, loadedRttMs - baselineRttMs) else 0L

        VpnStateHolder.updateUploadProtectionStats(
            protectionActive = enabled,
            baselinePingMs = baselineRttMs,
            loadedPingMs = loadedRttMs,
            queueDelayMs = queueDelay,
            currentUploadCapKbps = if (state.mode == LimitMode.UNLIMITED || state.effectiveUploadBytesPerSec <= 0) 0 else (state.effectiveUploadBytesPerSec / 1024L).toInt(),
            queueSizePackets = flowScheduler.currentPacketCount,
            droppedPacketsCount = flowScheduler.droppedPacketsCounter.get(),
        )
    }

    private suspend fun transmitLoop() {
        while (scope.isActive && isRunning.get()) {
            val queued = flowScheduler.dequeue()
            if (queued == null) {
                delay(2)
                continue
            }

            while (scope.isActive && isRunning.get()) {
                if (speedLimitController.uploadLimiter.tryConsume(queued.length)) {
                    tunWriter.enqueue(queued.packet, queued.length)
                    break
                } else {
                    delay(1)
                }
            }
        }
    }

    companion object {
        private const val TAG = "TrafficControl"
    }
}
