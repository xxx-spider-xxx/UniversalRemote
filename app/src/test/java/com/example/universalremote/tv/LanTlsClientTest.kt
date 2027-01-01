package com.example.universalremote.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanTlsClientTest {
    @Test
    fun inMemoryCertPinStore_normalizesHostCase() {
        val store = InMemoryCertPinStore()
        store.put("192.168.1.50", "AA:BB")
        assertEquals("AA:BB", store.get("192.168.1.50"))
        assertEquals("AA:BB", store.get(" 192.168.1.50 "))
        assertNull(store.get("192.168.1.51"))
    }

    @Test
    fun inMemoryCertPinStore_removeDropsPinSoNextConnectReTrusts() {
        val store = InMemoryCertPinStore()
        store.put("192.168.1.50", "AA:BB")
        store.remove(" 192.168.1.50 ")
        // Removing the pin is what makes the "Re-trust" action work: the next handshake
        // sees no stored pin and trusts the new certificate.
        assertNull(store.get("192.168.1.50"))
        assertEquals(
            CertPinDecision.TrustOnFirstUse,
            resolveCertPin(store.get("192.168.1.50"), "CC:DD", "192.168.1.50")
        )
    }

    @Test
    fun resolveCertPin_trustsOnFirstUseWhenNoPinStored() {
        val decision = resolveCertPin(existingPin = null, presentedFingerprint = "AA:BB", host = "192.168.1.50")
        assertEquals(CertPinDecision.TrustOnFirstUse, decision)
    }

    @Test
    fun resolveCertPin_matchesStoredPin() {
        val decision = resolveCertPin(existingPin = "AA:BB", presentedFingerprint = "AA:BB", host = "192.168.1.50")
        assertEquals(CertPinDecision.Matches, decision)
    }

    @Test
    fun resolveCertPin_reportsChangedCertWithHost() {
        val decision = resolveCertPin(existingPin = "AA:BB", presentedFingerprint = "CC:DD", host = "192.168.1.50")
        assertEquals(CertPinDecision.Changed("192.168.1.50"), decision)
    }

    @Test
    fun lanSslContext_usesModernTlsProtocol() {
        val context = LanTlsClient.lanSslContext()
        val protocol = context.protocol
        assertTrue("Expected TLSv1.2 or TLSv1.3 but got $protocol", protocol == "TLSv1.2" || protocol == "TLSv1.3")
    }
}
