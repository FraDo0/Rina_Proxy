package io.github.frado0.rinaproxy.vpn.shaper

import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.LimitMode

/**
 * 🛡️ Bidirectional rate and mode controller (Speed Limit Controller)
 *
 * Mode rules:
 *  - ADAPTIVE: upload fixed at a 100 KB/s dynamic adaptive ceiling, download Unlimited (no limit), not editable
 *  - UNLIMITED (Max): both upload and download Unlimited (no limit), not editable
 *  - MANUAL: upload and download follow the user-configured uploadLimitBytes / downloadLimitBytes, editable
 */
class SpeedLimitController {

    val uploadLimiter = TokenBucketLimiter(100L * 1024L)
    val downloadLimiter = TokenBucketLimiter(0L)
    val uploadController = UploadController(100L * 1024L)

    fun applySettingsAndSample(
        baselineRttMs: Long,
        loadedRttMs: Long,
        settings: AppSettings,
    ): SpeedLimitState {
        val mode = settings.limitMode
        val uploadCap = settings.uploadLimitBytes
        val downloadCap = settings.downloadLimitBytes

        val effectiveUploadBytesPerSec: Long = when (mode) {
            LimitMode.UNLIMITED -> 0L
            LimitMode.MANUAL -> uploadCap
            LimitMode.ADAPTIVE -> {
                uploadController.evaluate(
                    baselineRttMs = baselineRttMs,
                    loadedRttMs = loadedRttMs,
                    configuredMaximumBytes = 100L * 1024L, // 100 KB/s fixed ceiling
                    adaptiveMinimumBytes = 32L * 1024L,
                )
            }
        }

        val effectiveDownloadBytesPerSec: Long = when (mode) {
            LimitMode.UNLIMITED -> 0L
            LimitMode.MANUAL -> downloadCap
            LimitMode.ADAPTIVE -> 0L // Unlimited for download
        }

        uploadLimiter.updateRate(effectiveUploadBytesPerSec)
        downloadLimiter.updateRate(effectiveDownloadBytesPerSec)

        return SpeedLimitState(
            effectiveUploadBytesPerSec = effectiveUploadBytesPerSec,
            effectiveDownloadBytesPerSec = effectiveDownloadBytesPerSec,
            mode = mode,
        )
    }

    data class SpeedLimitState(
        val effectiveUploadBytesPerSec: Long,
        val effectiveDownloadBytesPerSec: Long,
        val mode: LimitMode,
    )
}
