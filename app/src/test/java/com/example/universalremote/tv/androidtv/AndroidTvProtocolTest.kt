package com.example.universalremote.tv.androidtv

import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidTvProtocolTest {
    @Test
    fun selfSignedClientCert_generatesValidRsaX509Certificate() {
        val identity = SelfSignedClientCert.generate("UniversalRemote")
        assertEquals("X.509", identity.certificate.type)
        assertEquals("RSA", identity.certificate.publicKey.algorithm)
        assertEquals(3, identity.certificate.version)
        identity.certificate.checkValidity()
        identity.certificate.verify(identity.certificate.publicKey)
    }

    @Test
    fun parseHexPin_validatesSixHexCharacters() {
        assertArrayEquals(
            byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0x12.toByte()),
            parseHexPin("abcd12")
        )
        assertNull(parseHexPin("12345"))
        assertNull(parseHexPin("1234567"))
        assertNull(parseHexPin("GHIJKL"))
    }

    @Test
    fun computeAndroidTvPairingSecret_matchesExpectedSha256AndRejectsWrongPin() {
        val client = SelfSignedClientCert.generate("Client")
        val server = SelfSignedClientCert.generate("Server")
        val clientKey = client.certificate.publicKey as RSAPublicKey
        val serverKey = server.certificate.publicKey as RSAPublicKey
        val suffix = byteArrayOf(0x42, 0x99.toByte())

        val expected =
            MessageDigest
                .getInstance("SHA-256")
                .apply {
                    update(clientKey.modulus.toUnsignedBytes())
                    update(clientKey.publicExponent.toUnsignedBytes())
                    update(serverKey.modulus.toUnsignedBytes())
                    update(serverKey.publicExponent.toUnsignedBytes())
                    update(suffix)
                }.digest()

        val validPin = "%02X%02X%02X".format(expected[0], suffix[0], suffix[1])
        val derived = computeAndroidTvPairingSecret(client.certificate, server.certificate, validPin)
        assertTrue(derived.isSuccess)
        assertArrayEquals(expected, derived.getOrThrow())

        val wrongFirstByte = (expected[0].toInt() xor 0xFF) and 0xFF
        val invalidPin = "%02X%02X%02X".format(wrongFirstByte, suffix[0], suffix[1])
        assertTrue(computeAndroidTvPairingSecret(client.certificate, server.certificate, invalidPin).isFailure)
    }

    @Test
    fun allKeysAndAppsMapForAndroidTv() {
        RemoteKey.entries.forEach { key ->
            assertNotNull("Missing Android TV keycode for $key", key.toAndroidTvKeyCode())
        }
        TvApp.entries.forEach { app ->
            val link = app.toAndroidTvAppLink()
            assertNotNull("Missing Android TV app link for $app", link)
            assertTrue(link!!.startsWith("https://"))
        }
    }

    @Test
    fun messageBuilders_produceDecodableFrames() {
        val req = decodeProto(buildPairingRequestMessage())
        assertEquals(2L, req.getVarint(1))
        assertEquals(200L, req.getVarint(2))
        assertTrue(req.hasField(10))

        val keyMsg = decodeProto(buildRemoteKeyInject(23))
        assertEquals(23L, keyMsg.getMessage(10)?.getVarint(1))
        assertEquals(3L, keyMsg.getMessage(10)?.getVarint(2))

        val ping = decodeProto(buildRemotePingResponse(99L))
        assertEquals(99L, ping.getMessage(9)?.getVarint(1))
    }
}
