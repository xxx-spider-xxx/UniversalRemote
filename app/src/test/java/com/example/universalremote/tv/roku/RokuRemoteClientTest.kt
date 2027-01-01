package com.example.universalremote.tv.roku

import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RokuRemoteClientTest {
    @Test
    fun allRemoteKeysMapToRokuEcpKeys() {
        RemoteKey.entries.forEach { key ->
            assertNotNull("Missing Roku mapping for $key", key.toRokuKey())
        }
    }

    @Test
    fun buildRokuUrl_onlyAllowsLocalLanIps() {
        assertEquals(
            "http://192.168.1.42:8060/keypress/Home",
            buildRokuUrl("192.168.1.42", "keypress/Home")
        )
        assertEquals(
            "http://10.0.0.5:8060/query/device-info",
            buildRokuUrl("10.0.0.5", "/query/device-info")
        )
        assertNull(buildRokuUrl("8.8.8.8", "keypress/Home"))
        assertNull(buildRokuUrl("example.com", "keypress/Home"))
        assertNull(buildRokuUrl("", "keypress/Home"))
    }

    @Test
    fun parseRokuDeviceName_prefersFriendlyThenUserThenModel() {
        assertEquals(
            "Living Room Roku",
            parseRokuDeviceName(
                "<device-info><friendly-device-name>Living Room Roku</friendly-device-name><model-name>Roku Ultra</model-name></device-info>"
            )
        )
        assertEquals(
            "Bedroom TV",
            parseRokuDeviceName("<device-info><user-device-name>Bedroom TV</user-device-name></device-info>")
        )
        assertEquals(
            "Roku Express",
            parseRokuDeviceName("<device-info><model-name>Roku Express</model-name></device-info>")
        )
        assertNull(parseRokuDeviceName("<device-info></device-info>"))
    }

    @Test
    fun allAppsMapToRokuChannelIds() {
        TvApp.entries.forEach { app ->
            val appId = app.toRokuAppId()
            assertNotNull("Missing Roku appId for $app", appId)
            assertEquals("http://192.168.1.42:8060/launch/$appId", buildRokuUrl("192.168.1.42", "launch/$appId"))
        }
    }
}
