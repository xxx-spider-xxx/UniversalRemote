package com.example.universalremote.tv.wol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WakeOnLanTest {
    @Test
    fun parseMacAddress_acceptsCommonFormats() {
        val expected =
            byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte())
        assertArrayEquals(expected, parseMacAddress("AA:BB:CC:DD:EE:FF"))
        assertArrayEquals(expected, parseMacAddress("aa-bb-cc-dd-ee-ff"))
        assertArrayEquals(expected, parseMacAddress("aabb.ccdd.eeff"))
        assertArrayEquals(expected, parseMacAddress("  AA:bb:CC:dd:EE:ff  "))
    }

    @Test
    fun parseMacAddress_rejectsInvalidInputs() {
        assertNull(parseMacAddress(""))
        assertNull(parseMacAddress("AA:BB:CC:DD:EE"))
        assertNull(parseMacAddress("AA:BB:CC:DD:EE:FF:00"))
        assertNull(parseMacAddress("GG:BB:CC:DD:EE:FF"))
    }

    @Test
    fun buildMagicPacket_creates102ByteWolFrame() {
        val mac = parseMacAddress("01:02:03:04:05:06")
        assertNotNull(mac)
        val packet = buildMagicPacket(mac!!)
        assertEquals(102, packet.size)
        for (i in 0 until 6) {
            assertEquals(0xFF.toByte(), packet[i])
        }
        for (repeat in 0 until 16) {
            val slice = packet.copyOfRange(6 + repeat * 6, 6 + (repeat + 1) * 6)
            assertArrayEquals(mac, slice)
        }
    }
}
