package io.github.frado0.rinaproxy.vpn.shaper

import android.os.SystemClock
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 🛡️ DRR per-flow fair queue scheduler (Deficit Round Robin Flow Scheduler)
 *
 * Core mechanism:
 * 1. Separate per-flow queues keyed by the session 4-tuple SessionKey.
 * 2. Round-robin scheduling: each flow is granted a transmission quantum (1500 bytes) in turn.
 * 3. Prevents congestion monopolies: a single long-lived connection (e.g. a large upload) cannot
 *    fill the whole queue pipe, so game packets, DNS and messages get immediate transmit chances.
 * 4. Stale-packet expiry: packets queued longer than 500ms are dropped automatically and counted,
 *    firmly preventing bufferbloat.
 */
class FlowScheduler(
    private val quantumBytes: Int = DEFAULT_QUANTUM_BYTES,
    private val maxQueueSizePackets: Int = MAX_TOTAL_PACKETS,
    private val packetExpirationMs: Long = DEFAULT_EXPIRATION_MS,
) {

    data class QueuedPacket(
        val key: SessionKey,
        val packet: ByteArray,
        val length: Int,
        val enqueuedAtMs: Long = SystemClock.elapsedRealtime(),
    )

    private class FlowQueue {
        val queue = ArrayDeque<QueuedPacket>()
        var deficit: Int = 0
    }

    private val flowMap = ConcurrentHashMap<SessionKey, FlowQueue>()
    private val flowKeys = ArrayDeque<SessionKey>()

    val droppedPacketsCounter = AtomicLong(0L)
    @Volatile
    var currentPacketCount = 0
        private set

    @Synchronized
    fun enqueue(key: SessionKey, packet: ByteArray, length: Int): Boolean {
        val now = SystemClock.elapsedRealtime()

        // Global capacity check: drop expired packets or reject when over the limit
        if (currentPacketCount >= maxQueueSizePackets) {
            purgeExpiredPackets(now)
            if (currentPacketCount >= maxQueueSizePackets) {
                droppedPacketsCounter.incrementAndGet()
                return false
            }
        }

        val flow = flowMap.getOrPut(key) {
            flowKeys.addLast(key)
            FlowQueue()
        }

        flow.queue.addLast(QueuedPacket(key, packet, length, now))
        currentPacketCount++
        return true
    }

    @Synchronized
    fun dequeue(): QueuedPacket? {
        val now = SystemClock.elapsedRealtime()
        purgeExpiredPackets(now)

        if (currentPacketCount == 0 || flowKeys.isEmpty()) {
            return null
        }

        var attempts = 0
        val totalFlows = flowKeys.size

        while (attempts < totalFlows && !flowKeys.isEmpty()) {
            val key = flowKeys.removeFirst()
            val flow = flowMap[key]

            if (flow == null || flow.queue.isEmpty()) {
                flowMap.remove(key)
                attempts++
                continue
            }

            flow.deficit += quantumBytes

            while (!flow.queue.isEmpty()) {
                val head = flow.queue.peekFirst() ?: break
                if (head.length <= flow.deficit) {
                    flow.deficit -= head.length
                    flow.queue.removeFirst()
                    currentPacketCount--

                    if (!flow.queue.isEmpty()) {
                        flowKeys.addLast(key)
                    } else {
                        flowMap.remove(key)
                    }
                    return head
                } else {
                    break
                }
            }

            if (!flow.queue.isEmpty()) {
                flowKeys.addLast(key)
            } else {
                flowMap.remove(key)
            }
            attempts++
        }

        return null
    }

    @Synchronized
    private fun purgeExpiredPackets(nowMs: Long) {
        val iterator = flowMap.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val flow = entry.value
            while (!flow.queue.isEmpty()) {
                val head = flow.queue.peekFirst() ?: break
                if (nowMs - head.enqueuedAtMs > packetExpirationMs) {
                    flow.queue.removeFirst()
                    currentPacketCount--
                    droppedPacketsCounter.incrementAndGet()
                } else {
                    break
                }
            }
            if (flow.queue.isEmpty()) {
                iterator.remove()
            }
        }
    }

    @Synchronized
    fun clear() {
        flowMap.clear()
        flowKeys.clear()
        currentPacketCount = 0
    }

    companion object {
        private const val DEFAULT_QUANTUM_BYTES = 1500
        private const val MAX_TOTAL_PACKETS = 512
        private const val DEFAULT_EXPIRATION_MS = 500L
    }
}
