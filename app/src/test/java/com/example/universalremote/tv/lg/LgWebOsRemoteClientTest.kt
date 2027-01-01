package com.example.universalremote.tv.lg

import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LgWebOsRemoteClientTest {

    @Test
    fun buildLgRequestUrl_onlyAllowsLocalLanIps() {
        assertEquals("wss://192.168.1.60:3001", buildLgRequestUrl("192.168.1.60", useTls = true))
        assertEquals("ws://192.168.1.60:3000", buildLgRequestUrl("192.168.1.60", useTls = false))
        assertEquals("wss://[fe80::1]:3001", buildLgRequestUrl("fe80::1", useTls = true))
        assertNull(buildLgRequestUrl("8.8.8.8", useTls = false))
        assertNull(buildLgRequestUrl("example.com", useTls = true))
    }

    @Test
    fun buildLgPointerFrame_formatsButtonFrame() {
        assertEquals("type:button\nname:ENTER\n\n", buildLgPointerFrame("ENTER"))
    }

    @Test
    fun remoteKeysMapToExpectedLgCommands() {
        assertEquals(
            LgKeyCommand.Ssap("ssap://audio/volumeUp"),
            RemoteKey.VOLUME_UP.toLgCommand(muted = false),
        )
        assertEquals(
            LgKeyCommand.Ssap("ssap://system/turnOff"),
            RemoteKey.POWER.toLgCommand(muted = false),
        )
        assertEquals(
            LgKeyCommand.PointerButton("HOME"),
            RemoteKey.HOME.toLgCommand(muted = false),
        )
        assertEquals(
            LgKeyCommand.PointerButton("ENTER"),
            RemoteKey.OK.toLgCommand(muted = false),
        )
    }

    @Test
    fun allAppsMapToLgAppIds() {
        TvApp.entries.forEach { app ->
            assertEquals(true, app.toLgAppId()?.isNotBlank())
        }
    }
}
