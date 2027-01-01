package com.example.universalremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvNetworkUtilsTest {

    @Test
    fun normalizeHost_acceptsValidHostsAndStripsBrackets() {
        assertEquals("192.168.1.50", normalizeHost("  192.168.1.50  "))
        assertEquals("fe80::1", normalizeHost("[fe80::1]"))
        assertEquals("fe80::1", normalizeHost("fe80::1"))
    }

    @Test
    fun normalizeHost_rejectsBlankSchemesPathsAndMismatchedBrackets() {
        assertNull(normalizeHost(""))
        assertNull(normalizeHost("   "))
        assertNull(normalizeHost("http://192.168.1.50"))
        assertNull(normalizeHost("wss://192.168.1.50:8002"))
        assertNull(normalizeHost("192.168.1.50/path"))
        assertNull(normalizeHost("192.168.1.50?foo=bar"))
        assertNull(normalizeHost("192.168.1.50#frag"))
        assertNull(normalizeHost("192.168.1.50 1"))
        assertNull(normalizeHost("[fe80::1"))
        assertNull(normalizeHost("fe80::1]"))
    }

    @Test
    fun isLocalLanIp_acceptsPrivateLinkLocalAndLoopbackIps() {
        assertTrue(isLocalLanIp("10.0.0.1"))
        assertTrue(isLocalLanIp("172.16.0.1"))
        assertTrue(isLocalLanIp("172.31.255.254"))
        assertTrue(isLocalLanIp("192.168.1.50"))
        assertTrue(isLocalLanIp("169.254.10.20"))
        assertTrue(isLocalLanIp("127.0.0.1"))
        assertTrue(isLocalLanIp("fe80::1"))
        assertTrue(isLocalLanIp("[fe80::1]"))
        assertTrue(isLocalLanIp("fd12:3456:789a::1"))
        assertTrue(isLocalLanIp("fc00::1"))
        assertTrue(isLocalLanIp("::1"))
    }

    @Test
    fun isLocalLanIp_rejectsPublicIpsHostnamesAndMalformedInputs() {
        assertFalse(isLocalLanIp("8.8.8.8"))
        assertFalse(isLocalLanIp("172.15.255.255"))
        assertFalse(isLocalLanIp("172.32.0.1"))
        assertFalse(isLocalLanIp("192.169.1.1"))
        assertFalse(isLocalLanIp("0.0.0.0"))
        assertFalse(isLocalLanIp("010.0.0.1"))
        assertFalse(isLocalLanIp("2001:4860:4860::8888"))
        assertFalse(isLocalLanIp("example.com"))
        assertFalse(isLocalLanIp("localhost"))
        assertFalse(isLocalLanIp("fe80::1%wlan0"))
        assertFalse(isLocalLanIp("999.168.1.1"))
        assertFalse(isLocalLanIp(""))
    }
}
