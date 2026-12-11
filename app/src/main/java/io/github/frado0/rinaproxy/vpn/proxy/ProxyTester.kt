package io.github.frado0.rinaproxy.vpn.proxy

import android.os.SystemClock
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException

sealed interface ProxyTestResult {
    data class Success(val elapsedMillis: Long) : ProxyTestResult
    data class Failure(val reason: String) : ProxyTestResult
}

/**
 * Validates proxy connectivity via active TCP handshake probe.
 */
object ProxyTester {

    private const val TIMEOUT_MS = 12_000L

    private const val PROBE_HOST = "1.1.1.1"
    private const val PROBE_PORT = 443

    private val passthroughProtector = object : SocketProtector {
        override fun protect(socket: Socket): Boolean = true
        override fun protect(socket: DatagramSocket): Boolean = true
    }

    suspend fun test(profile: ProxyProfile): ProxyTestResult = withContext(Dispatchers.IO) {
        if (profile.host.isBlank()) return@withContext ProxyTestResult.Failure("Please enter server address")
        if (profile.port !in 1..65535) return@withContext ProxyTestResult.Failure("Invalid port number (1-65535)")

        val startedAt = SystemClock.elapsedRealtime()
        try {
            withTimeout(TIMEOUT_MS) {
                val address = InetSocketAddress(
                    InetAddress.getByName(profile.host),
                    profile.port,
                )
                val client = ProxyClient(profile, address, passthroughProtector)
                client.connectTcp(InetAddress.getByName(PROBE_HOST), PROBE_PORT).close()
            }
            ProxyTestResult.Success(SystemClock.elapsedRealtime() - startedAt)
        } catch (e: TimeoutCancellationException) {
            ProxyTestResult.Failure("Connection timeout, please check address and network")
        } catch (e: UnknownHostException) {
            ProxyTestResult.Failure("Failed to resolve server address: ${profile.host}")
        } catch (e: Exception) {
            ProxyTestResult.Failure(e.message ?: e.javaClass.simpleName)
        }
    }
}
