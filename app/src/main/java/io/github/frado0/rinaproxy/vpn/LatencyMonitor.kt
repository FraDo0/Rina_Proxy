package io.github.frado0.rinaproxy.vpn

import android.os.SystemClock
import android.util.Log
import io.github.frado0.rinaproxy.data.model.LatencyStatus
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.vpn.proxy.ProxyClient
import io.github.frado0.rinaproxy.vpn.proxy.SocketProtector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.LinkedList
import kotlin.math.abs
import kotlin.math.max

/**
 * ⚡ Live connection quality and latency monitor (LatencyMonitor)
 *
 * Features:
 * 1. Dynamic adaptive probe frequency: one probe every 2.5s normally, every 1.0s when latency
 *    degrades or low-latency mode is on.
 * 2. Low-overhead probing: measures RTT via lightweight TCP SYN / handshake, minimal network cost.
 * 3. Metric computation: RTT ping, jitter, and sliding-window live packet loss.
 * 4. Derives Baseline RTT and Loaded RTT to provide QueueDelay for adaptive upload protection.
 */
class LatencyMonitor(
    private val scope: CoroutineScope,
    private val profile: ProxyProfile,
    private val proxyAddress: InetSocketAddress,
    private val protector: SocketProtector,
    private val onProbeSampleDetailed: (baselineRtt: Long, loadedRtt: Long, pingMs: Long, jitterMs: Long, lossPercent: Float) -> Unit,
) {

    private var monitorJob: Job? = null
    private val sampleWindow = LinkedList<Long>()
    private val probeResultWindow = LinkedList<Boolean>()

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start() {
        if (isRunning) return
        isRunning = true
        sampleWindow.clear()
        probeResultWindow.clear()

        monitorJob = scope.launch(Dispatchers.IO) {
            val probeClient = ProxyClient(profile, proxyAddress, protector)
            val probeTarget = try {
                InetAddress.getByName(PROBE_HOST)
            } catch (e: Exception) {
                InetAddress.getByName("1.1.1.1")
            }

            var currentInterval = INTERVAL_NORMAL_MS

            while (isActive && isRunning) {
                val startRealtime = SystemClock.elapsedRealtime()
                val success = probeOnce(probeClient, probeTarget)
                val elapsedMs = SystemClock.elapsedRealtime() - startRealtime

                synchronized(probeResultWindow) {
                    if (probeResultWindow.size >= WINDOW_SIZE) {
                        probeResultWindow.removeFirst()
                    }
                    probeResultWindow.addLast(success)
                }

                if (success) {
                    synchronized(sampleWindow) {
                        if (sampleWindow.size >= WINDOW_SIZE) {
                            sampleWindow.removeFirst()
                        }
                        sampleWindow.addLast(elapsedMs)
                    }
                }

                val metrics = calculateMetrics()
                VpnStateHolder.updateLatencyMetrics(
                    pingMs = metrics.pingMs,
                    jitterMs = metrics.jitterMs,
                    packetLossPercent = metrics.lossPercent,
                    rating = metrics.rating,
                )

                onProbeSampleDetailed(
                    metrics.baselineRtt,
                    metrics.loadedRtt,
                    metrics.pingMs,
                    metrics.jitterMs,
                    metrics.lossPercent,
                )

                if (metrics.rating == LatencyStatus.FAIR ||
                    metrics.rating == LatencyStatus.POOR ||
                    metrics.rating == LatencyStatus.CRITICAL
                ) {
                    currentInterval = INTERVAL_DEGRADED_MS
                } else {
                    currentInterval = INTERVAL_NORMAL_MS
                }

                delay(currentInterval)
            }
        }
    }

    fun stop() {
        isRunning = false
        monitorJob?.cancel()
        monitorJob = null
    }

    private suspend fun probeOnce(client: ProxyClient, target: InetAddress): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val socket = client.connectTcp(target, PROBE_PORT)
                socket.close()
                true
            } catch (e: Exception) {
                false
            }
        }

    private fun calculateMetrics(): LatencyMetrics {
        val samples: List<Long>
        val probeResults: List<Boolean>
        synchronized(sampleWindow) {
            samples = sampleWindow.toList()
        }
        synchronized(probeResultWindow) {
            probeResults = probeResultWindow.toList()
        }

        val totalProbes = probeResults.size
        val failedProbes = probeResults.count { !it }
        val lossPercent = if (totalProbes > 0) {
            (failedProbes.toFloat() / totalProbes) * 100f
        } else {
            0f
        }

        if (samples.isEmpty()) {
            return LatencyMetrics(-1L, -1L, -1L, -1L, lossPercent, LatencyStatus.UNKNOWN)
        }

        val loadedRtt = samples.last()
        val baselineRtt = samples.minOrNull() ?: loadedRtt
        val avgPing = samples.average()

        var totalDev = 0.0
        for (s in samples) {
            totalDev += abs(s - avgPing)
        }
        val jitterMs = (totalDev / samples.size).toLong()

        val rating = when {
            lossPercent > 10f || loadedRtt > 250 -> LatencyStatus.CRITICAL
            loadedRtt > 150 || jitterMs > 30 -> LatencyStatus.POOR
            loadedRtt > 80 || jitterMs > 15 -> LatencyStatus.FAIR
            loadedRtt > 40 || jitterMs > 6 -> LatencyStatus.GOOD
            else -> LatencyStatus.EXCELLENT
        }

        return LatencyMetrics(baselineRtt, loadedRtt, loadedRtt, jitterMs, lossPercent.coerceIn(0f, 100f), rating)
    }

    private data class LatencyMetrics(
        val baselineRtt: Long,
        val loadedRtt: Long,
        val pingMs: Long,
        val jitterMs: Long,
        val lossPercent: Float,
        val rating: LatencyStatus,
    )

    companion object {
        private const val TAG = "LatencyMonitor"
        private const val PROBE_HOST = "1.1.1.1"
        private const val PROBE_PORT = 443
        private const val WINDOW_SIZE = 15
        private const val INTERVAL_NORMAL_MS = 2500L
        private const val INTERVAL_DEGRADED_MS = 1000L
    }
}
