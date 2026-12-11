package io.github.frado0.rinaproxy.util

import java.util.Locale

/** Formats a byte count into a human-readable form. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    var value = bytes / 1024.0
    val units = arrayOf("KB", "MB", "GB", "TB")
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return String.format(Locale.US, if (value >= 100) "%.0f %s" else "%.1f %s", value, units[index])
}

/** Formats bytes per second as a network speed (KB/s, MB/s). */
fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond < 1024) return "$bytesPerSecond B/s"
    var value = bytesPerSecond / 1024.0
    val units = arrayOf("KB/s", "MB/s", "GB/s")
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return String.format(Locale.US, if (value >= 100) "%.0f %s" else "%.1f %s", value, units[index])
}

/**
 * Converts bytes per second into a bit-rate display.
 * Network rates are conventionally counted in bits (1 byte = 8 bits), matching the
 * reference implementation's Mbit/s convention.
 */
fun formatBitrate(bytesPerSecond: Long): String {
    val bits = bytesPerSecond * 8
    return when {
        bits < 1_000 -> "$bits bit/s"
        bits < 1_000_000 -> String.format(Locale.US, "%.1f kbit/s", bits / 1_000.0)
        bits < 1_000_000_000 -> String.format(Locale.US, "%.1f Mbit/s", bits / 1_000_000.0)
        else -> String.format(Locale.US, "%.2f Gbit/s", bits / 1_000_000_000.0)
    }
}

/** Formats a duration in milliseconds as h:mm:ss / m:ss. */
fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
