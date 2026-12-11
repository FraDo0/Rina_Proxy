package io.github.frado0.rinaproxy.vpn

import android.os.SystemClock
import android.system.OsConstants
import android.util.Log
import io.github.frado0.rinaproxy.vpn.log.LogLevel
import io.github.frado0.rinaproxy.vpn.log.TunnelLog
import io.github.frado0.rinaproxy.vpn.net.HostRegistry
import io.github.frado0.rinaproxy.vpn.net.PacketBuilder
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import io.github.frado0.rinaproxy.vpn.net.TcpHeader
import io.github.frado0.rinaproxy.vpn.net.seqAdvance
import io.github.frado0.rinaproxy.vpn.net.seqLessOrEqual
import io.github.frado0.rinaproxy.vpn.net.seqLessThan
import io.github.frado0.rinaproxy.vpn.net.toInetAddress
import io.github.frado0.rinaproxy.vpn.proxy.ProxyClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * A userspace endpoint of one TCP connection.
 *
 * To the local kernel, this object plays the target server: it answers SYN-ACK,
 * acknowledges data, and sends FIN; the real traffic flows through the tunnel
 * established by [ProxyClient].
 *
 * An important reliability simplification: data written toward the TUN is handed to the
 * local kernel and never crosses a lossy link, so no congestion control is needed.
 * As long as the peer's advertised receive window is strictly respected, no packets are
 * lost; timeout-based retransmission is only a last-resort fallback.
 */
class TcpSession(
    val key: SessionKey,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val proxyClient: ProxyClient,
    private val tun: TunWriter,
    mtu: Int,
    private val appResolver: AppResolver?,
    private val speedLimitController: io.github.frado0.rinaproxy.vpn.shaper.SpeedLimitController? = null,
    private val onFinished: (SessionKey) -> Unit,
) {

    private enum class State { CONNECTING, ESTABLISHED, CLOSED }

    private val mss = (mtu - IPV4_TCP_HEADER_SIZE).coerceIn(536, 1460)
    private val lock = Object()
    private val outputBuffer = ByteArray(mtu + 80)
    private val closed = AtomicBoolean(false)

    /** Upload data queue; bounded — queue pressure is fed back to the app via the TCP receive window. */
    private val upstream = Channel<ByteArray>(capacity = UPSTREAM_QUEUE_SIZE)

    @Volatile
    private var state = State.CONNECTING

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var job: Job? = null

    @Volatile
    var lastActivity: Long = SystemClock.elapsedRealtime()
        private set

    // ---- Send direction (us → kernel)
    private val initialSequence = Random.nextLong(0, 0xFFFF_FFFFL)
    private var sendUnacked = initialSequence
    private var sendNext = initialSequence
    private var peerWindow = 65535
    private val retransmitQueue = ArrayDeque<Segment>()
    private var finSent = false

    // ---- Receive direction (kernel → us)
    private var receiveNext = 0L
    private var pendingUpstreamBytes = 0
    private var upstreamClosed = false

    private class Segment(val sequence: Long, val data: ByteArray)

    /** Handles SYN: records the sequence number and starts connecting to the proxy asynchronously. */
    fun open(syn: TcpHeader) {
        synchronized(lock) {
            receiveNext = seqAdvance(syn.sequence, 1)
            peerWindow = syn.window
        }
        job = scope.launch(ioDispatcher) {
            // The UID lookup must happen while the socket is still up, hence before the tunnel is established
            val packageName = appResolver?.resolve(OsConstants.IPPROTO_TCP, key)
            val target = HostRegistry.describe(key.destIp, key.destPort)

            val connected = try {
                proxyClient.connectTcp(key.destIp.toInetAddress(), key.destPort)
            } catch (e: Exception) {
                Log.d(TAG, "Connect failed $key: ${e.message}")
                TunnelLog.connect(
                    target = target,
                    packageName = packageName,
                    status = e.message?.take(48) ?: "Failed",
                    level = LogLevel.FAILURE,
                )
                // Reply RST immediately so the app gets "connection refused" at once instead of waiting for a timeout
                sendReset()
                finish()
                return@launch
            }
            TunnelLog.connect(target, packageName, "OK", LogLevel.SUCCESS)

            val accepted = synchronized(lock) {
                if (state != State.CONNECTING) {
                    false
                } else {
                    socket = connected
                    state = State.ESTABLISHED
                    sendSynAck()
                    true
                }
            }
            if (!accepted) {
                runCatching { connected.close() }
                return@launch
            }

            VpnStateHolder.sessionCounter.incrementAndGet()
            launch(ioDispatcher) { pumpUpstream(connected) }
            pumpDownstream(connected)
        }
    }

    /** Handles one TCP segment from the kernel. */
    fun onPacket(header: TcpHeader, buffer: ByteArray, payloadOffset: Int, payloadLength: Int) {
        lastActivity = SystemClock.elapsedRealtime()

        if (header.isRst) {
            finish()
            return
        }

        synchronized(lock) {
            peerWindow = header.window
            if (header.isAck) releaseAcknowledged(header.acknowledgment)
            lock.notifyAll()
        }

        // A repeated SYN means our SYN-ACK was lost (or the proxy was not connected yet); resend it
        if (header.isSyn) {
            synchronized(lock) {
                if (state == State.ESTABLISHED) sendSynAck()
            }
            return
        }

        if (state == State.CLOSED) {
            sendReset()
            return
        }

        val accepted = if (payloadLength > 0) {
            acceptData(header.sequence, buffer, payloadOffset, payloadLength)
        } else {
            0
        }

        if (header.isFin) {
            acceptFin(seqAdvance(header.sequence, accepted))
        }
    }

    /** @return the number of bytes actually accepted, used to locate an accompanying FIN's sequence number. */
    private fun acceptData(sequence: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        val chunk = synchronized(lock) {
            when {
                sequence == receiveNext -> buffer.copyOfRange(offset, offset + length)
                // Retransmitted old data, or out-of-order data that should not appear on the TUN: answer both with an ACK
                else -> {
                    sendAck()
                    return 0
                }
            }
        }

        // A failed trySend means upstream backlog: do not advance receiveNext; the peer pauses on
        // the zero window, and pumpUpstream advertises the new window once the queue drains.
        if (!upstream.trySend(chunk).isSuccess) {
            synchronized(lock) { sendAck() }
            return 0
        }
        synchronized(lock) {
            receiveNext = seqAdvance(receiveNext, length)
            pendingUpstreamBytes += length
            sendAck()
        }
        return length
    }

    private fun acceptFin(finSequence: Long) {
        synchronized(lock) {
            if (upstreamClosed) {
                sendAck()
                return
            }
            if (finSequence != receiveNext) return
            receiveNext = seqAdvance(receiveNext, 1)
            upstreamClosed = true
            sendAck()
        }
        // Close the upload queue; once the writer coroutine drains it, shutdownOutput tells the proxy the request has ended
        upstream.close()
    }

    // ------------------------------------------------------------ Data pumps

    private suspend fun pumpUpstream(socket: Socket) {
        try {
            val output = socket.getOutputStream()
            for (chunk in upstream) {
                speedLimitController?.uploadLimiter?.consumeBlocking(chunk.size)
                output.write(chunk)
                output.flush()
                VpnStateHolder.uploadCounter.addAndGet(chunk.size.toLong())
                synchronized(lock) {
                    val before = advertisedWindow()
                    pendingUpstreamBytes = max(0, pendingUpstreamBytes - chunk.size)
                    if (state == State.ESTABLISHED && before < mss && advertisedWindow() >= mss) {
                        sendAck()
                    }
                }
            }
            runCatching { socket.shutdownOutput() }
        } catch (e: Exception) {
            Log.d(TAG, "Upstream closed $key: ${e.message}")
            finish()
        }
    }

    private fun pumpDownstream(socket: Socket) {
        try {
            val input = socket.getInputStream()
            val buffer = ByteArray(mss)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                speedLimitController?.downloadLimiter?.consumeBlocking(read)
                VpnStateHolder.downloadCounter.addAndGet(read.toLong())
                sendData(buffer, read)
            }
            sendFin()
        } catch (e: Exception) {
            Log.d(TAG, "Downstream closed $key: ${e.message}")
            if (state == State.ESTABLISHED) sendReset()
            finish()
        }
    }

    /** Chops data returned by the proxy into MSS-sized chunks written back to the TUN, throttled by the peer's window. */
    private fun sendData(data: ByteArray, length: Int) {
        var offset = 0
        while (offset < length) {
            val chunk = min(mss, length - offset)
            if (!awaitSendWindow(chunk)) throw IOException("Session closed")
            synchronized(lock) {
                if (state != State.ESTABLISHED) throw IOException("Session closed")
                val sequence = sendNext
                val size = PacketBuilder.writeTcp(
                    output = outputBuffer,
                    sourceIp = key.destIp,
                    sourcePort = key.destPort,
                    destIp = key.sourceIp,
                    destPort = key.sourcePort,
                    sequence = sequence,
                    acknowledgment = receiveNext,
                    flags = TcpHeader.ACK or TcpHeader.PSH,
                    window = advertisedWindow(),
                    payload = data,
                    payloadOffset = offset,
                    payloadLength = chunk,
                )
                tun.enqueue(outputBuffer, size)
                sendNext = seqAdvance(sequence, chunk)
                retransmitQueue.addLast(Segment(sequence, data.copyOfRange(offset, offset + chunk)))
            }
            offset += chunk
        }
    }

    /** Waits until the window can fit [needed] bytes; retransmits the head segment if ACKs are long overdue. @return false means the session is closed. */
    private fun awaitSendWindow(needed: Int): Boolean {
        synchronized(lock) {
            var lastRetransmit = SystemClock.elapsedRealtime()
            while (state == State.ESTABLISHED) {
                val inflight = (sendNext - sendUnacked).toInt()
                val allowed = min(max(peerWindow, mss), MAX_INFLIGHT)
                if (inflight + needed <= allowed) return true

                lock.wait(WINDOW_POLL_MS)
                val now = SystemClock.elapsedRealtime()
                if (now - lastRetransmit >= RETRANSMIT_TIMEOUT_MS) {
                    retransmitUnacknowledged()
                    lastRetransmit = now
                }
            }
            return false
        }
    }

    // --------------------------------------------------------- Packet sending

    private fun sendSynAck() {
        val size = PacketBuilder.writeTcp(
            output = outputBuffer,
            sourceIp = key.destIp,
            sourcePort = key.destPort,
            destIp = key.sourceIp,
            destPort = key.sourcePort,
            sequence = initialSequence,
            acknowledgment = receiveNext,
            flags = TcpHeader.SYN or TcpHeader.ACK,
            window = advertisedWindow(),
            mss = mss,
        )
        tun.enqueue(outputBuffer, size)
        // The SYN itself consumes one sequence number
        if (sendNext == initialSequence) sendNext = seqAdvance(initialSequence, 1)
    }

    private fun sendAck() {
        val size = PacketBuilder.writeTcp(
            output = outputBuffer,
            sourceIp = key.destIp,
            sourcePort = key.destPort,
            destIp = key.sourceIp,
            destPort = key.sourcePort,
            sequence = sendNext,
            acknowledgment = receiveNext,
            flags = TcpHeader.ACK,
            window = advertisedWindow(),
        )
        tun.enqueue(outputBuffer, size)
    }

    private fun sendFin() {
        synchronized(lock) {
            if (finSent || state != State.ESTABLISHED) return
            finSent = true
            val size = PacketBuilder.writeTcp(
                output = outputBuffer,
                sourceIp = key.destIp,
                sourcePort = key.destPort,
                destIp = key.sourceIp,
                destPort = key.sourcePort,
                sequence = sendNext,
                acknowledgment = receiveNext,
                flags = TcpHeader.FIN or TcpHeader.ACK,
                window = advertisedWindow(),
            )
            tun.enqueue(outputBuffer, size)
            sendNext = seqAdvance(sendNext, 1)
        }
    }

    private fun sendReset() {
        // Separate buffer: this method may be called while another thread is using outputBuffer
        val buffer = ByteArray(IPV4_TCP_HEADER_SIZE)
        val size = synchronized(lock) {
            PacketBuilder.writeTcp(
                output = buffer,
                sourceIp = key.destIp,
                sourcePort = key.destPort,
                destIp = key.sourceIp,
                destPort = key.sourcePort,
                sequence = sendNext,
                acknowledgment = receiveNext,
                flags = TcpHeader.RST or TcpHeader.ACK,
                window = 0,
            )
        }
        tun.enqueue(buffer, size)
    }

    /** The caller must hold [lock]. */
    private fun retransmitUnacknowledged() {
        val first = retransmitQueue.firstOrNull() ?: return
        val size = PacketBuilder.writeTcp(
            output = outputBuffer,
            sourceIp = key.destIp,
            sourcePort = key.destPort,
            destIp = key.sourceIp,
            destPort = key.sourcePort,
            sequence = first.sequence,
            acknowledgment = receiveNext,
            flags = TcpHeader.ACK or TcpHeader.PSH,
            window = advertisedWindow(),
            payload = first.data,
            payloadOffset = 0,
            payloadLength = first.data.size,
        )
        tun.enqueue(outputBuffer, size)
    }

    /** Drops acknowledged segments. The caller must hold [lock]. */
    private fun releaseAcknowledged(acknowledgment: Long) {
        if (!seqLessThan(sendUnacked, acknowledgment)) return
        if (!seqLessOrEqual(acknowledgment, sendNext)) return
        sendUnacked = acknowledgment
        while (true) {
            val segment = retransmitQueue.firstOrNull() ?: break
            val end = seqAdvance(segment.sequence, segment.data.size)
            if (seqLessOrEqual(end, acknowledgment)) retransmitQueue.removeFirst() else break
        }
    }

    /** Remaining receive window; shrinks under upstream backlog, advertising a zero window to pause the app when needed. */
    private fun advertisedWindow(): Int =
        (RECEIVE_WINDOW - pendingUpstreamBytes).coerceIn(0, RECEIVE_WINDOW)

    fun finish() {
        if (!closed.compareAndSet(false, true)) return
        val wasEstablished = synchronized(lock) {
            val established = state == State.ESTABLISHED
            state = State.CLOSED
            lock.notifyAll()
            established
        }
        if (wasEstablished) VpnStateHolder.sessionCounter.decrementAndGet()

        upstream.close()
        runCatching { socket?.close() }
        job?.cancel()
        onFinished(key)
    }

    private companion object {
        const val TAG = "TcpSession"
        const val IPV4_TCP_HEADER_SIZE = 40
        const val RECEIVE_WINDOW = 65535
        const val MAX_INFLIGHT = 65535
        const val UPSTREAM_QUEUE_SIZE = 64
        const val RETRANSMIT_TIMEOUT_MS = 400L
        const val WINDOW_POLL_MS = 100L
    }
}
