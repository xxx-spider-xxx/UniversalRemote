package com.example.universalremote.tv.ir

import com.example.universalremote.tv.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IrBlasterTest {

    @Test
    fun allRemoteKeysEncodeForEveryIrProfile() {
        IrProfile.entries.forEach { profile ->
            RemoteKey.entries.forEach { key ->
                val signal = encodeIrKey(profile, key)
                assertNotNull("Missing IR signal for $profile / $key", signal)
                assertTrue("Frequency must be positive for $profile", signal!!.frequencyHz in 30_000..56_000)
                assertTrue("Pattern must have even mark/space count", signal.patternMicros.size % 2 == 0)
                assertTrue("All durations must be positive", signal.patternMicros.all { it > 0 })
            }
        }
    }

    @Test
    fun encodeNecFrame_uses38kHzAnd9000UsHeader() {
        val signal = encodeNecFrame(address = 0x04, command = 0x08)
        assertEquals(38_000, signal.frequencyHz)
        assertEquals(9000, signal.patternMicros[0])
        assertEquals(4500, signal.patternMicros[1])
        // Header (2) + 32 bits * 2 (64) + trailer (2) = 68
        assertEquals(68, signal.patternMicros.size)
    }

    @Test
    fun encodeSamsungNecxFrame_uses38kHzAnd4500UsHeader() {
        val signal = encodeSamsungNecxFrame(address = 0x07, command = 0x02)
        assertEquals(38_000, signal.frequencyHz)
        assertEquals(4500, signal.patternMicros[0])
        assertEquals(4500, signal.patternMicros[1])
        assertEquals(68, signal.patternMicros.size)
    }

    @Test
    fun encodeSonySirc12_uses40kHzAnd2400UsHeader() {
        val signal = encodeSonySirc12(address = 0x01, command = 0x15)
        assertEquals(40_000, signal.frequencyHz)
        assertEquals(2400, signal.patternMicros[0])
        assertEquals(600, signal.patternMicros[1])
        // Header (2) + 12 bits * 2 (24) = 26
        assertEquals(26, signal.patternMicros.size)
    }
}
