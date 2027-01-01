package com.example.universalremote.tv.discovery

import com.example.universalremote.tv.TvBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TvDiscoveryTest {
    @Test
    fun parseAndClassify_detectsRokuSamsungAndLg() {
        val rokuPacket =
            """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=3600
            ST: roku:ecp
            USN: uuid:roku:ecp:X0000000
            LOCATION: http://192.168.1.42:8060/
            """.trimIndent()
        val roku = classifySsdpTv(parseSsdpResponse(rokuPacket, "192.168.1.42")!!)
        assertNotNull(roku)
        assertEquals(TvBrand.ROKU, roku!!.brand)
        assertEquals("192.168.1.42", roku.host)

        val samsungPacket =
            """
            HTTP/1.1 200 OK
            ST: urn:samsung.com:device:RemoteControlReceiver:1
            LOCATION: http://192.168.1.50:7676/smp_2_
            """.trimIndent()
        val samsung = classifySsdpTv(parseSsdpResponse(samsungPacket, "192.168.1.50")!!)
        assertNotNull(samsung)
        assertEquals(TvBrand.SAMSUNG, samsung!!.brand)

        val lgPacket =
            """
            HTTP/1.1 200 OK
            ST: urn:lge-com:service:webos-second-screen:1
            LOCATION: http://192.168.1.60:1999/
            """.trimIndent()
        val lg = classifySsdpTv(parseSsdpResponse(lgPacket, "192.168.1.60")!!)
        assertNotNull(lg)
        assertEquals(TvBrand.LG_WEBOS, lg!!.brand)
    }

    @Test
    fun parseSsdpResponse_rejectsPublicIps() {
        val publicPacket =
            """
            HTTP/1.1 200 OK
            ST: roku:ecp
            LOCATION: http://8.8.8.8:8060/
            """.trimIndent()
        assertNull(parseSsdpResponse(publicPacket, "8.8.8.8"))
    }
}
