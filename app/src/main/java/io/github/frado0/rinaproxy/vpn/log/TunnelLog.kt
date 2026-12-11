package io.github.frado0.rinaproxy.vpn.log

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LogKind {
    SERVICE,
    DNS,
    CONNECT,
}

/** Determines the log line's background color, semantically aligned with the reference implementation. */
enum class LogLevel {
    NEUTRAL,
    SUCCESS,
    NOTICE,
    FAILURE,
}

data class LogEntry(
    val id: Long,
    val timestampMillis: Long,
    val kind: LogKind,
    val title: String,
    val status: String? = null,
    val packageName: String? = null,
    val level: LogLevel = LogLevel.NEUTRAL,
)

/**
 * Tunnel activity log.
 *
 * Fixed-capacity ring buffer that drops the oldest entry when full — the log exists
 * only to observe what is happening right now; it need not and should not grow forever.
 */
object TunnelLog {

    private const val CAPACITY = 600

    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>()
    private var nextId = 1L

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun service(title: String, level: LogLevel = LogLevel.NOTICE) {
        append(LogKind.SERVICE, title, null, null, level)
    }

    fun dns(query: String, packageName: String?) {
        append(LogKind.DNS, query, null, packageName, LogLevel.NEUTRAL)
    }

    fun connect(target: String, packageName: String?, status: String?, level: LogLevel) {
        append(LogKind.CONNECT, target, status, packageName, level)
    }

    fun clear() {
        synchronized(lock) { buffer.clear() }
        _entries.value = emptyList()
    }

    private fun append(
        kind: LogKind,
        title: String,
        status: String?,
        packageName: String?,
        level: LogLevel,
    ) {
        val snapshot = synchronized(lock) {
            buffer.addLast(
                LogEntry(
                    id = nextId++,
                    timestampMillis = System.currentTimeMillis(),
                    kind = kind,
                    title = title,
                    status = status,
                    packageName = packageName,
                    level = level,
                ),
            )
            while (buffer.size > CAPACITY) buffer.removeFirst()
            buffer.toList()
        }
        _entries.value = snapshot
    }
}
