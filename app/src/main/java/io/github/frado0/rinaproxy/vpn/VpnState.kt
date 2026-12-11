package io.github.frado0.rinaproxy.vpn

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class VpnStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class VpnState(
    val status: VpnStatus = VpnStatus.DISCONNECTED,
    val profileId: String? = null,
    val profileName: String? = null,
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    /** Instantaneous rate over the most recent sampling period, in bytes per second. */
    val uploadBytesPerSecond: Long = 0L,
    val downloadBytesPerSecond: Long = 0L,
    val activeSessions: Int = 0,
    /** [android.os.SystemClock.elapsedRealtime] time base, 0 means not connected. */
    val connectedSince: Long = 0L,
    val errorMessage: String? = null,
    /** ⚡ Live ping RTT latency (ms), -1 means not measured */
    val pingMs: Long = -1L,
    /** ⚡ Latency jitter (ms), -1 means not measured */
    val jitterMs: Long = -1L,
    /** ⚡ Packet loss (%) */
    val packetLossPercent: Float = 0f,
    /** ⚡ Live connection quality rating */
    val latencyRating: io.github.frado0.rinaproxy.data.model.LatencyStatus = io.github.frado0.rinaproxy.data.model.LatencyStatus.UNKNOWN,
    /** ⚡ Game mode active state */
    val gameModeActive: Boolean = false,
    /** 🔄 Auto recovery active state */
    val autoRecoveryActive: Boolean = false,
    /** 🔄 Total auto recovery trigger count */
    val recoveryCount: Int = 0,
    /** 🛡️ Whether upload protection is in effect */
    val uploadProtectionActive: Boolean = true,
    /** 🛡️ Idle baseline latency Baseline RTT (ms) */
    val baselinePingMs: Long = -1L,
    /** 🛡️ Loaded latency Loaded RTT (ms) */
    val loadedPingMs: Long = -1L,
    /** 🛡️ Queue delay (ms) */
    val queueDelayMs: Long = 0L,
    /** 🛡️ Current Upload Cap (KB/s) */
    val currentUploadCapKbps: Int = 1024,
    /** 🛡️ Number of packets waiting in queue */
    val queueSizePackets: Int = 0,
    /** 🛡️ Total overdue packets recorded as dropped */
    val droppedPacketsCount: Long = 0L,
) {
    val isActive: Boolean get() = status == VpnStatus.CONNECTING || status == VpnStatus.CONNECTED
}

/**
 * Runtime state shared between the service and the UI.
 *
 * VpnService and the UI run in the same process, so an in-memory singleton is enough —
 * no Binder or broadcasts needed.
 */
object VpnStateHolder {

    private val _state = MutableStateFlow(VpnState())
    val state: StateFlow<VpnState> = _state.asStateFlow()

    /** Written at high frequency by the forwarding threads, hence atomic counters instead of touching StateFlow per packet. */
    val uploadCounter = AtomicLong(0)
    val downloadCounter = AtomicLong(0)
    val sessionCounter = AtomicInteger(0)

    // Previous frame for rate sampling
    private var lastSampleAt = 0L
    private var lastUpload = 0L
    private var lastDownload = 0L

    fun onConnecting(profileId: String, profileName: String) {
        uploadCounter.set(0)
        downloadCounter.set(0)
        sessionCounter.set(0)
        lastSampleAt = 0L
        lastUpload = 0L
        lastDownload = 0L
        _state.value = VpnState(
            status = VpnStatus.CONNECTING,
            profileId = profileId,
            profileName = profileName,
        )
    }

    fun onConnected(connectedSince: Long) {
        _state.update { it.copy(status = VpnStatus.CONNECTED, connectedSince = connectedSince) }
    }

    fun onError(message: String) {
        _state.update {
            it.copy(status = VpnStatus.ERROR, errorMessage = message, connectedSince = 0L)
        }
    }

    fun updateLatencyMetrics(
        pingMs: Long,
        jitterMs: Long,
        packetLossPercent: Float,
        rating: io.github.frado0.rinaproxy.data.model.LatencyStatus,
    ) {
        _state.update {
            it.copy(
                pingMs = pingMs,
                jitterMs = jitterMs,
                packetLossPercent = packetLossPercent,
                latencyRating = rating,
            )
        }
    }

    fun updateGameModeAndRecovery(gameMode: Boolean, autoRecovery: Boolean) {
        _state.update {
            it.copy(
                gameModeActive = gameMode,
                autoRecoveryActive = autoRecovery,
            )
        }
    }

    fun incrementRecoveryCount() {
        _state.update {
            it.copy(recoveryCount = it.recoveryCount + 1)
        }
    }

    fun updateUploadProtectionStats(
        protectionActive: Boolean,
        baselinePingMs: Long,
        loadedPingMs: Long,
        queueDelayMs: Long,
        currentUploadCapKbps: Int,
        queueSizePackets: Int,
        droppedPacketsCount: Long,
    ) {
        _state.update {
            it.copy(
                uploadProtectionActive = protectionActive,
                baselinePingMs = baselinePingMs,
                loadedPingMs = loadedPingMs,
                queueDelayMs = queueDelayMs,
                currentUploadCapKbps = currentUploadCapKbps,
                queueSizePackets = queueSizePackets,
                droppedPacketsCount = droppedPacketsCount,
            )
        }
    }

    fun onDisconnected() {
        _state.value = VpnState()
    }

    /** Called periodically by a timer in the service to sync atomic counters into UI state and compute instantaneous rates. */
    fun publishCounters() {
        val now = SystemClock.elapsedRealtime()
        val upload = uploadCounter.get()
        val download = downloadCounter.get()
        val elapsed = now - lastSampleAt

        // First sample has no baseline; rate is 0 to avoid treating the cumulative value as instantaneous
        val uploadRate = if (lastSampleAt > 0 && elapsed > 0) {
            (upload - lastUpload) * 1000 / elapsed
        } else {
            0L
        }
        val downloadRate = if (lastSampleAt > 0 && elapsed > 0) {
            (download - lastDownload) * 1000 / elapsed
        } else {
            0L
        }
        lastSampleAt = now
        lastUpload = upload
        lastDownload = download

        _state.update {
            if (!it.isActive) {
                it
            } else {
                it.copy(
                    uploadBytes = upload,
                    downloadBytes = download,
                    uploadBytesPerSecond = uploadRate.coerceAtLeast(0),
                    downloadBytesPerSecond = downloadRate.coerceAtLeast(0),
                    activeSessions = sessionCounter.get(),
                )
            }
        }
    }
}
