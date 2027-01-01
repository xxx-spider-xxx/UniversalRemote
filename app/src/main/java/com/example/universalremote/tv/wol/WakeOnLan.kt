package com.example.universalremote.tv.wol

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

private const val MAC_BYTE_COUNT = 6
private const val MAGIC_PACKET_REPEATS = 16
private const val MAGIC_PACKET_SIZE = MAC_BYTE_COUNT + MAC_BYTE_COUNT * MAGIC_PACKET_REPEATS

internal fun parseMacAddress(rawMac: String): ByteArray? {
    val cleaned = rawMac.trim().uppercase()
    if (cleaned.isEmpty()) return null
    val hex = cleaned.replace(":", "").replace("-", "").replace(".", "")
    if (hex.length != 12 || !hex.all { it in '0'..'9' || it in 'A'..'F' }) {
        return null
    }
    return ByteArray(MAC_BYTE_COUNT) { index ->
        hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

internal fun buildMagicPacket(macBytes: ByteArray): ByteArray {
    require(macBytes.size == MAC_BYTE_COUNT) { "MAC address must be $MAC_BYTE_COUNT bytes" }
    val packet = ByteArray(MAGIC_PACKET_SIZE)
    for (i in 0 until MAC_BYTE_COUNT) {
        packet[i] = 0xFF.toByte()
    }
    for (repeat in 0 until MAGIC_PACKET_REPEATS) {
        val offset = MAC_BYTE_COUNT + repeat * MAC_BYTE_COUNT
        macBytes.copyInto(packet, destinationOffset = offset)
    }
    return packet
}

object WakeOnLan {
    fun send(
        rawMac: String,
        broadcastAddress: String = "255.255.255.255",
        port: Int = 9,
    ): Result<Unit> = runCatching {
        val macBytes = parseMacAddress(rawMac)
            ?: throw IllegalArgumentException("Invalid MAC address (expected AA:BB:CC:DD:EE:FF)")
        val magicPacket = buildMagicPacket(macBytes)
        val address = InetAddress.getByName(broadcastAddress)
        DatagramSocket().use { socket ->
            socket.broadcast = true
            val datagram = DatagramPacket(magicPacket, magicPacket.size, address, port)
            // Send twice for reliability over Wi-Fi UDP broadcast
            socket.send(datagram)
            socket.send(datagram)
        }
    }
}
