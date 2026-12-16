package io.github.frado0.rinaproxy.vpn

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.vpn.net.Ipv4Header
import io.github.frado0.rinaproxy.vpn.net.PROTO_TCP
import io.github.frado0.rinaproxy.vpn.net.PROTO_UDP
import io.github.frado0.rinaproxy.vpn.net.PacketBuilder
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import io.github.frado0.rinaproxy.vpn.net.TcpHeader
import io.github.frado0.rinaproxy.vpn.net.UdpHeader
import io.github.frado0.rinaproxy.vpn.net.seqAdvance
import io.github.frado0.rinaproxy.vpn.proxy.ProxyClient
import io.github.frado0.rinaproxy.vpn.proxy.SocketProtector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tunnel main loop: reads IP packets from the TUN, dispatches them to sessions by
 * protocol, and writes responses back to the TUN.
 *
 * Reads and writes each get a dedicated thread; each session's blocking proxy IO runs
 * on a scalable thread pool.
 */
class TunnelEngine(
    private val tunInterface: ParcelFileDescriptor,
    private val profile: ProxyProfile,
    proxyAddress: InetSocketAddress,
    private val mtu: Int,
    private val protector: SocketProtector,
    private val firewall: PerAppFirewall?,
    val speedLimitController: io.github.frado0.rinaproxy.vpn.shaper.SpeedLimitController? = null,
) : TunWriter {

    private val running = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "rinaproxy-io").apply { isDaemon = true }
    }
    private val ioDispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val proxyClient = ProxyClient(profile, proxyAddress, protector)

    private val tcpSessions = ConcurrentHashMap<SessionKey, TcpSession>()
    private val udpSessions = ConcurrentHashMap<SessionKey, UdpSession>()

    private val writeQueue = ArrayBlockingQueue<ByteArray>(WRITE_QUEUE_SIZE)

    private var readerThread: Thread? = null
    private var writerThread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        readerThread = Thread(::readLoop, "rinaproxy-tun-read").apply { start() }
        writerThread = Thread(::writeLoop, "rinaproxy-tun-write").apply { start() }
        scope.launch { housekeepingLoop() }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        tcpSessions.values.toList().forEach { it.finish() }
        udpSessions.values.toList().forEach { it.finish() }
        tcpSessions.clear()
        udpSessions.clear()
        scope.cancel()
        readerThread?.interrupt()
        writerThread?.interrupt()
        executor.shutdownNow()
        runCatching { tunInterface.close() }
    }

    // ------------------------------------------------------------- Read

    private fun readLoop() {
        val input = FileInputStream(tunInterface.fileDescriptor)
        val buffer = ByteArray(mtu + HEADROOM)
        try {
            while (running.get()) {
                val length = input.read(buffer)
                if (length <= 0) continue
                dispatch(buffer, length)
            }
        } catch (e: Exception) {
            if (running.get()) Log.w(TAG, "TUN read interrupted: ${e.message}")
        } finally {
            runCatching { input.close() }
        }
    }

    private fun dispatch(buffer: ByteArray, length: Int) {
        val ip = Ipv4Header.parse(buffer, length) ?: return
        when (ip.protocol) {
            PROTO_TCP -> handleTcp(ip, buffer)
            PROTO_UDP -> handleUdp(ip, buffer)
            else -> Unit
        }
    }

    private fun handleTcp(ip: Ipv4Header, buffer: ByteArray) {
        val tcp = TcpHeader.parse(buffer, ip.headerLength, ip.payloadLength) ?: return
        val key = SessionKey(ip.sourceIp, tcp.sourcePort, ip.destIp, tcp.destPort)
        val payloadOffset = ip.headerLength + tcp.dataOffset
        val payloadLength = ip.totalLength - payloadOffset
        if (payloadLength < 0) return

        val existing = tcpSessions[key]
        if (existing != null) {
            existing.onPacket(tcp, buffer, payloadOffset, payloadLength)
            return
        }

        if (!tcp.isSyn) {
            if (!tcp.isRst) sendReset(key, tcp)
            return
        }
        if (tcpSessions.size >= MAX_TCP_SESSIONS) {
            Log.w(TAG, "TCP session limit reached, rejecting new connection")
            sendReset(key, tcp)
            return
        }

        // Per-app allow/block: resolve the owner while the initiating socket is still up,
        // and refuse the connection outright instead of opening a proxy session for it.
        val packageName = firewall?.resolveApp(PROTO_TCP, key)
        if (firewall?.shouldBlock(packageName) == true) {
            sendReset(key, tcp)
            return
        }

        val session = TcpSession(
            key = key,
            scope = scope,
            ioDispatcher = ioDispatcher,
            proxyClient = proxyClient,
            tun = this,
            mtu = mtu,
            packageName = packageName,
            speedLimitController = speedLimitController,
            onFinished = { tcpSessions.remove(it) },
        )
        // putIfAbsent prevents concurrent duplicate sessions on SYN retransmission
        val raced = tcpSessions.putIfAbsent(key, session)
        if (raced != null) {
            raced.onPacket(tcp, buffer, payloadOffset, payloadLength)
        } else {
            session.open(tcp)
        }
    }

    private fun handleUdp(ip: Ipv4Header, buffer: ByteArray) {
        val udp = UdpHeader.parse(buffer, ip.headerLength, ip.payloadLength) ?: return
        val key = SessionKey(ip.sourceIp, udp.sourcePort, ip.destIp, udp.destPort)
        val payloadOffset = ip.headerLength + UdpHeader.SIZE
        val payloadLength = udp.payloadLength
        if (payloadLength <= 0) return

        val session = udpSessions[key] ?: run {
            if (udpSessions.size >= MAX_UDP_SESSIONS) return

            // Same per-app check as TCP: resolve on the first datagram, then refuse
            // to forward anything for a blocked app's flow.
            val packageName = firewall?.resolveApp(PROTO_UDP, key)
            if (firewall?.shouldBlock(packageName) == true) return

            val created = UdpSession(
                key = key,
                scope = scope,
                ioDispatcher = ioDispatcher,
                proxyClient = proxyClient,
                profile = profile,
                protector = protector,
                tun = this,
                packageName = packageName,
                speedLimitController = speedLimitController,
                onFinished = { udpSessions.remove(it) },
            )
            udpSessions.putIfAbsent(key, created) ?: created
        }
        session.send(buffer.copyOfRange(payloadOffset, payloadOffset + payloadLength))
    }

    /** Sends RST for packets with no session, so apps fail fast instead of hanging on a connect timeout. */
    private fun sendReset(key: SessionKey, tcp: TcpHeader) {
        val buffer = ByteArray(40)
        val payloadEnd = if (tcp.isSyn) 1 else 0
        val size = PacketBuilder.writeTcp(
            output = buffer,
            sourceIp = key.destIp,
            sourcePort = key.destPort,
            destIp = key.sourceIp,
            destPort = key.sourcePort,
            sequence = tcp.acknowledgment,
            acknowledgment = seqAdvance(tcp.sequence, payloadEnd),
            flags = TcpHeader.RST or TcpHeader.ACK,
            window = 0,
        )
        enqueue(buffer, size)
    }

    // ------------------------------------------------------------- Write

    override fun enqueue(packet: ByteArray, length: Int) {
        if (!running.get()) return
        if (!writeQueue.offer(packet.copyOf(length))) {
            Log.w(TAG, "TUN write queue full, dropping 1 packet")
        }
    }

    private fun writeLoop() {
        val output = FileOutputStream(tunInterface.fileDescriptor)
        try {
            while (running.get()) {
                val packet = writeQueue.poll(500, TimeUnit.MILLISECONDS) ?: continue
                output.write(packet)
            }
        } catch (e: Exception) {
            if (running.get()) Log.w(TAG, "TUN write interrupted: ${e.message}")
        } finally {
            runCatching { output.close() }
        }
    }

    /** ⚡ Recycles idle/stale sessions and refreshes UDP channels to restore the connection */
    fun recycleStaleSessions() {
        val now = SystemClock.elapsedRealtime()
        val idleThreshold = 15_000L
        tcpSessions.values.filter { now - it.lastActivity > idleThreshold }.forEach { it.finish() }
        udpSessions.values.forEach { it.finish() }
    }

    // --------------------------------------------------------- Periodic maintenance

    private suspend fun housekeepingLoop() {
        while (scope.isActive && running.get()) {
            delay(HOUSEKEEPING_INTERVAL_MS)
            val now = SystemClock.elapsedRealtime()
            tcpSessions.values.toList()
                .filter { now - it.lastActivity > TCP_IDLE_TIMEOUT_MS }
                .forEach { it.finish() }
            udpSessions.values.toList()
                .filter { now - it.lastActivity > it.idleTimeoutMs }
                .forEach { it.finish() }
        }
    }

    private companion object {
        const val TAG = "TunnelEngine"
        const val HEADROOM = 80
        const val WRITE_QUEUE_SIZE = 1024
        const val MAX_TCP_SESSIONS = 512
        const val MAX_UDP_SESSIONS = 256
        const val TCP_IDLE_TIMEOUT_MS = 300_000L
        const val HOUSEKEEPING_INTERVAL_MS = 5_000L
    }
}
