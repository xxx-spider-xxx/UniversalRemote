package com.example.universalremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CertMismatchHandlingTest {
    @Test
    fun certMismatchStatus_namesTheHostAndAsksForReTrust() {
        assertEquals(
            "Certificate for 192.168.1.50 changed — re-trust this TV to continue",
            certMismatchStatus("192.168.1.50"),
        )
    }

    @Test
    fun connectionFailureMessage_prefersMismatchOverTransportError() {
        assertEquals(
            certMismatchStatus("192.168.1.50"),
            connectionFailureMessage("192.168.1.50", "Certificate for 192.168.1.50 changed"),
        )
    }

    @Test
    fun connectionFailureMessage_fallsBackToTransportError() {
        assertEquals("Error: socket timeout", connectionFailureMessage(null, "socket timeout"))
        assertEquals("Error: Connection failed", connectionFailureMessage(null, ""))
        assertEquals("Error: Connection failed", connectionFailureMessage(null, null))
    }

    @Test
    fun allowsPlainHttpFallback_onlyOnFirstSecureAttemptWithoutMismatch() {
        assertTrue(allowsPlainHttpFallback(allowFallback = true, useTls = true, pendingMismatchHost = null))
        // Older webOS TVs only speak plain ws on port 3000, so downgrade is still allowed here.
        assertFalse(allowsPlainHttpFallback(allowFallback = false, useTls = true, pendingMismatchHost = null))
        assertFalse(allowsPlainHttpFallback(allowFallback = true, useTls = false, pendingMismatchHost = null))
        // A pending cert mismatch must not be bypassed by silently dropping to unencrypted.
        assertFalse(allowsPlainHttpFallback(allowFallback = true, useTls = true, pendingMismatchHost = "192.168.1.50"))
    }
}