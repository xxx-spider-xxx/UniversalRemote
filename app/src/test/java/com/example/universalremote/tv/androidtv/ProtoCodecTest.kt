package com.example.universalremote.tv.androidtv

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtoCodecTest {
    @Test
    fun encodeAndDecode_roundTripsNestedMessagesAndVarints() {
        val bytes =
            encodeProto {
                writeVarintField(1, 2L)
                writeVarintField(2, 200L)
                writeMessageField(10) {
                    writeStringField(1, "androidtvremote")
                    writeStringField(2, "UniversalRemote")
                }
            }
        val decoded = decodeProto(bytes)
        assertEquals(2L, decoded.getVarint(1))
        assertEquals(200L, decoded.getVarint(2))
        assertTrue(decoded.hasField(10))
        val nested = decoded.getMessage(10)!!
        assertEquals("androidtvremote", String(nested.getBytes(1)!!, Charsets.UTF_8))
        assertEquals("UniversalRemote", String(nested.getBytes(2)!!, Charsets.UTF_8))
    }

    @Test
    fun framedProto_roundTripsPayloadOverStream() {
        val payload = ByteArray(300) { (it % 127).toByte() }
        val output = ByteArrayOutputStream()
        writeFramedProto(output, payload)
        val input = ByteArrayInputStream(output.toByteArray())
        assertArrayEquals(payload, readFramedProto(input))
    }
}
