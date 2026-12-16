package io.github.frado0.rinaproxy.vpn.proxy

import android.util.Base64
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ProxyType
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket

/**
 * Client for communicating with upstream HTTP / SOCKS5 proxies.
 */
class ProxyClient(
    private val profile: ProxyProfile,
    private val proxyAddress: InetSocketAddress,
    private val protector: SocketProtector,
) {

    @Throws(IOException::class)
    fun connectTcp(destination: InetAddress, destinationPort: Int): Socket {
        val socket = openConnectedSocket()
        try {
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            socket.tcpNoDelay = true
            when (profile.type) {
                ProxyType.SOCKS5 -> socks5Connect(socket, destination, destinationPort)
                ProxyType.HTTP -> httpConnect(socket, destination, destinationPort)
            }
            socket.soTimeout = 0
            return socket
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    @Throws(IOException::class)
    fun openUdpAssociate(): UdpAssociation {
        require(profile.type == ProxyType.SOCKS5) { "UDP ASSOCIATE is only supported by SOCKS5" }
        val socket = openConnectedSocket()
        try {
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            socket.keepAlive = true
            negotiateAuth(socket.getInputStream(), socket.getOutputStream())

            val request = ByteArrayOutputStream().apply {
                write(SOCKS_VERSION)
                write(CMD_UDP_ASSOCIATE)
                write(0x00)
                write(ATYP_IPV4)
                write(byteArrayOf(0, 0, 0, 0))
                write(0)
                write(0)
            }
            socket.getOutputStream().apply {
                write(request.toByteArray())
                flush()
            }

            val bound = readSocks5Reply(socket.getInputStream())
            val relayHost = if (bound.address.isAnyLocalAddress) proxyAddress.address else bound.address
            socket.soTimeout = 0
            return UdpAssociation(socket, InetSocketAddress(relayHost, bound.port))
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    private fun openProtectedSocket(): Socket {
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.keepAlive = true
        runCatching {
            socket.sendBufferSize = 64 * 1024
            socket.receiveBufferSize = 64 * 1024
        }
        socket.bind(InetSocketAddress(0))
        if (!protector.protect(socket)) {
            runCatching { socket.close() }
            throw IOException("Failed to protect socket, tunnel may be closed")
        }
        return socket
    }

    /** Opens a protected socket, connects it to the proxy and upgrades it to TLS when the profile asks for it. */
    private fun openConnectedSocket(): Socket {
        val socket = openProtectedSocket()
        try {
            socket.connect(proxyAddress, CONNECT_TIMEOUT_MS)
            // Bounds the TLS handshake as well as the protocol handshake that follows
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            return tlsWrapIfNeeded(socket)
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    /**
     * Wraps the connected socket in TLS when the profile enables it.
     *
     * The certificate chain and the hostname are verified against the configured proxy host
     * using the system trust store — there is deliberately no way to skip verification, since
     * that would defeat the point of enabling TLS.
     */
    private fun tlsWrapIfNeeded(connected: Socket): Socket {
        if (!profile.tls) return connected
        val host = profile.host.trim()
        if (host.isEmpty()) throw IOException("TLS enabled but no proxy host is configured")
        val sslSocket = try {
            val factory = javax.net.ssl.SSLContext.getDefault().socketFactory
            factory.createSocket(connected, host, proxyAddress.port, true) as SSLSocket
        } catch (e: Exception) {
            throw IOException("Failed to start TLS to proxy: ${e.message}")
        }
        sslSocket.soTimeout = HANDSHAKE_TIMEOUT_MS
        try {
            sslSocket.startHandshake()
            HttpsURLConnection.getDefaultHostnameVerifier().verify(host, sslSocket.session)
        } catch (e: Exception) {
            runCatching { sslSocket.close() }
            throw IOException("TLS verification failed for proxy $host: ${e.message}")
        }
        return sslSocket
    }

    // ---------------------------------------------------------------- SOCKS5

    private fun socks5Connect(socket: Socket, destination: InetAddress, port: Int) {
        val input = socket.getInputStream()
        val output = socket.getOutputStream()
        negotiateAuth(input, output)

        val request = ByteArrayOutputStream().apply {
            write(SOCKS_VERSION)
            write(CMD_CONNECT)
            write(0x00)
            writeAddress(destination, port)
        }
        output.write(request.toByteArray())
        output.flush()
        readSocks5Reply(input)
    }

    private fun negotiateAuth(input: InputStream, output: OutputStream) {
        val methods = if (profile.requiresAuth) {
            byteArrayOf(SOCKS_VERSION.toByte(), 2, METHOD_NO_AUTH.toByte(), METHOD_USER_PASS.toByte())
        } else {
            byteArrayOf(SOCKS_VERSION.toByte(), 1, METHOD_NO_AUTH.toByte())
        }
        output.write(methods)
        output.flush()

        val greeting = input.readExactly(2)
        if (greeting[0].toInt() and 0xFF != SOCKS_VERSION) {
            throw IOException("Proxy returned non-SOCKS5 response")
        }
        when (val method = greeting[1].toInt() and 0xFF) {
            METHOD_NO_AUTH -> Unit
            METHOD_USER_PASS -> performUserPassAuth(input, output)
            0xFF -> throw IOException("Proxy rejected all authentication methods")
            else -> throw IOException("Proxy required unsupported authentication method: $method")
        }
    }

    private fun performUserPassAuth(input: InputStream, output: OutputStream) {
        val user = profile.username.toByteArray(Charsets.UTF_8)
        val pass = profile.password.toByteArray(Charsets.UTF_8)
        if (user.size > 255 || pass.size > 255) throw IOException("Username or password exceeds 255 bytes")

        val payload = ByteArrayOutputStream().apply {
            write(0x01)
            write(user.size)
            write(user)
            write(pass.size)
            write(pass)
        }
        output.write(payload.toByteArray())
        output.flush()

        val reply = input.readExactly(2)
        if (reply[1].toInt() != 0) throw IOException("Proxy authentication failed: invalid username or password")
    }

    private fun readSocks5Reply(input: InputStream): InetSocketAddress {
        val header = input.readExactly(4)
        if (header[0].toInt() and 0xFF != SOCKS_VERSION) throw IOException("SOCKS5 response format error")
        val reply = header[1].toInt() and 0xFF
        if (reply != 0) throw IOException(socksErrorMessage(reply))

        val address = when (val atyp = header[3].toInt() and 0xFF) {
            ATYP_IPV4 -> InetAddress.getByAddress(input.readExactly(4))
            ATYP_IPV6 -> InetAddress.getByAddress(input.readExactly(16))
            ATYP_DOMAIN -> {
                val length = input.readExactly(1)[0].toInt() and 0xFF
                val host = String(input.readExactly(length), Charsets.UTF_8)
                InetAddress.getByName(host)
            }

            else -> throw IOException("SOCKS5 response contained unknown address type: $atyp")
        }
        val portBytes = input.readExactly(2)
        val port = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)
        return InetSocketAddress(address, port)
    }

    // ------------------------------------------------------------ HTTP CONNECT

    private fun httpConnect(socket: Socket, destination: InetAddress, port: Int) {
        val hostLiteral = destination.toLiteral(port)
        val request = buildString {
            append("CONNECT ").append(hostLiteral).append(" HTTP/1.1\r\n")
            append("Host: ").append(hostLiteral).append("\r\n")
            if (profile.requiresAuth) {
                val token = Base64.encodeToString(
                    "${profile.username}:${profile.password}".toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP,
                )
                append("Proxy-Authorization: Basic ").append(token).append("\r\n")
            }
            append("Proxy-Connection: Keep-Alive\r\n")
            append("\r\n")
        }
        socket.getOutputStream().apply {
            write(request.toByteArray(Charsets.ISO_8859_1))
            flush()
        }

        val statusLine = socket.getInputStream().readHttpHeaders()
        val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
            ?: throw IOException("Proxy returned unparseable response: $statusLine")
        if (code !in 200..299) {
            throw IOException(
                when (code) {
                    407 -> "Proxy requires authentication (407)"
                    403 -> "Proxy refused destination (403)"
                    else -> "Proxy CONNECT failed: $statusLine"
                },
            )
        }
    }

    private fun InputStream.readHttpHeaders(): String {
        val statusLine = readLineCrLf()
        while (true) {
            val line = readLineCrLf()
            if (line.isEmpty()) break
        }
        return statusLine
    }

    private fun InputStream.readLineCrLf(): String {
        val buffer = StringBuilder()
        while (true) {
            val b = read()
            if (b < 0) {
                if (buffer.isEmpty()) throw IOException("Proxy closed connection unexpectedly")
                break
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.append(b.toChar())
            if (buffer.length > MAX_HEADER_LINE) throw IOException("Proxy header line too long")
        }
        return buffer.toString()
    }

    private fun ByteArrayOutputStream.writeAddress(address: InetAddress, port: Int) {
        when (address) {
            is Inet4Address -> {
                write(ATYP_IPV4)
                write(address.address)
            }

            is Inet6Address -> {
                write(ATYP_IPV6)
                write(address.address)
            }

            else -> throw IOException("Unsupported address type: $address")
        }
        write((port shr 8) and 0xFF)
        write(port and 0xFF)
    }

    companion object {
        const val SOCKS_VERSION = 0x05
        const val CMD_CONNECT = 0x01
        const val CMD_UDP_ASSOCIATE = 0x03
        const val ATYP_IPV4 = 0x01
        const val ATYP_DOMAIN = 0x03
        const val ATYP_IPV6 = 0x04

        private const val METHOD_NO_AUTH = 0x00
        private const val METHOD_USER_PASS = 0x02
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val HANDSHAKE_TIMEOUT_MS = 15_000
        private const val MAX_HEADER_LINE = 8192

        private fun socksErrorMessage(code: Int): String = when (code) {
            1 -> "SOCKS5: Internal proxy error"
            2 -> "SOCKS5: Connection forbidden by rules"
            3 -> "SOCKS5: Network unreachable"
            4 -> "SOCKS5: Host unreachable"
            5 -> "SOCKS5: Connection refused"
            6 -> "SOCKS5: TTL expired"
            7 -> "SOCKS5: Command not supported"
            8 -> "SOCKS5: Address type not supported"
            else -> "SOCKS5: Unknown error ($code)"
        }
    }
}

class UdpAssociation(
    private val controlSocket: Socket,
    val relayAddress: InetSocketAddress,
) : AutoCloseable {

    val isAlive: Boolean get() = !controlSocket.isClosed && controlSocket.isConnected

    override fun close() {
        runCatching { controlSocket.close() }
    }
}

@Throws(IOException::class)
internal fun InputStream.readExactly(count: Int): ByteArray {
    val buffer = ByteArray(count)
    var offset = 0
    while (offset < count) {
        val read = read(buffer, offset, count - offset)
        if (read < 0) throw IOException("Connection closed prematurely (needed ${count - offset} bytes)")
        offset += read
    }
    return buffer
}

internal fun InetAddress.toLiteral(port: Int): String =
    if (this is Inet6Address) "[${hostAddress}]:$port" else "${hostAddress}:$port"
