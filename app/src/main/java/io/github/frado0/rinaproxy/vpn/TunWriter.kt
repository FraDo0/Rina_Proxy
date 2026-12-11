package io.github.frado0.rinaproxy.vpn

/** Delivers constructed IP packets back to the TUN device. Implementations copy the data, so the buffer may be reused after the call. */
interface TunWriter {
    fun enqueue(packet: ByteArray, length: Int)
}
