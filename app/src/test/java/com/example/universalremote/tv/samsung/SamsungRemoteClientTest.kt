package com.example.universalremote.tv.samsung

import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungRemoteClientTest {

    @Test
    fun buildSamsungRemoteUrl_buildsEncodedWssUrlForIpv4AndIpv6() {
        val url = buildSamsungRemoteUrl("192.168.1.50", "ab+cd/ef=", "tok+1")
        assertNotNull(url)
        assertEquals(
            "wss://192.168.1.50:8002/api/v2/channels/samsung.remote.control?name=ab%2Bcd%2Fef%3D&token=tok%2B1",
            url,
        )

        val ipv6Url = buildSamsungRemoteUrl("fe80::1", "VW5pdmVyc2FsUmVtb3Rl", null)
        assertEquals(
            "wss://[fe80::1]:8002/api/v2/channels/samsung.remote.control?name=VW5pdmVyc2FsUmVtb3Rl",
            ipv6Url,
        )
    }

    @Test
    fun buildSamsungRemoteUrl_returnsNullForInvalidHost() {
        assertNull(buildSamsungRemoteUrl("", "name"))
        assertNull(buildSamsungRemoteUrl("http://192.168.1.50", "name"))
        assertNull(buildSamsungRemoteUrl("not a host", "name"))
    }

    @Test
    fun buildKeyPayload_formatsAndEscapesKeyCode() {
        val payload = buildKeyPayload("KEY_VOLUME\"\\UP")
        assertTrue(payload.contains("\"method\": \"ms.remote.control\""))
        assertTrue(payload.contains("\"Cmd\": \"Click\""))
        assertTrue(payload.contains("\"DataOfCmd\": \"KEY_VOLUME\\\"\\\\UP\""))
        assertTrue(payload.contains("\"TypeOfRemote\": \"SendRemoteKey\""))
    }

    @Test
    fun parseSamsungEvent_mapsChannelLifecycleEvents() {
        val connected = parseSamsungEvent("""{"event":"ms.channel.connect","data":{"token":"abc123"}}""")
        assertEquals(SamsungEvent.Connected("abc123"), connected)

        // A connect event with no token means an already-paired TV.
        assertEquals(SamsungEvent.Connected(null), parseSamsungEvent("""{"event":"ms.channel.connect"}"""))
        assertEquals(SamsungEvent.Unauthorized, parseSamsungEvent("""{"event":"ms.channel.unauthorized"}"""))
        assertEquals(SamsungEvent.TimedOut, parseSamsungEvent("""{"event":"ms.channel.timeOut"}"""))
        assertEquals(SamsungEvent.Ignored, parseSamsungEvent("""{"event":"ms.channel.clientConnect"}"""))
        assertEquals(SamsungEvent.Ignored, parseSamsungEvent("""{"event":"ms.channel.clientDisconnect"}"""))
    }

    @Test
    fun parseSamsungEvent_handlesErrorAndMalformedPayloads() {
        assertEquals(
            SamsungEvent.Error("TV returned an error"),
            parseSamsungEvent("""{"event":"ms.error"}"""),
        )
        assertEquals(
            SamsungEvent.Error("Device is not supported"),
            parseSamsungEvent("""{"event":"ms.error","data":{"message":"Device is not supported"}}"""),
        )
        // Unparseable JSON and missing event names degrade gracefully.
        assertEquals(SamsungEvent.Unknown(null), parseSamsungEvent("not json"))
        assertEquals(SamsungEvent.Unknown("ed.apps.launch"), parseSamsungEvent("""{"event":"ed.apps.launch"}"""))
    }

    @Test
    fun buildSamsungAppLaunchPayload_escapesAppId() {
        val payload = buildSamsungAppLaunchPayload("32019\"01\\018807")
        assertTrue(payload.contains("\"event\": \"ed.apps.launch\""))
        assertTrue(payload.contains("\"appId\": \"32019\\\"01\\\\018807\""))
    }

    @Test
    fun allRemoteKeysMapToSamsungKeyCodes() {
        RemoteKey.entries.forEach { key ->
            val code = key.toSamsungKeyCode()
            assertNotNull("Missing Samsung mapping for $key", code)
            assertTrue("Expected KEY_ prefix for $key", code!!.startsWith("KEY_"))
        }
    }

    @Test
    fun allAppsMapAndBuildLaunchPayload() {
        TvApp.entries.forEach { app ->
            val appId = app.toSamsungAppId()
            assertNotNull("Missing Samsung appId for $app", appId)
            val payload = buildSamsungAppLaunchPayload(appId!!)
            assertTrue(payload.contains("\"event\": \"ed.apps.launch\""))
            assertTrue(payload.contains("\"appId\": \"$appId\""))
        }
    }
}
