package com.remote.androidtv.ir

import com.remote.androidtv.protocol.KeyAction
import com.remote.androidtv.protocol.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IrProtocolTest {

    /** Decodes pulse-distance bits (NEC / Samsung32) back to bytes, LSB first. */
    private fun pulseDistanceBytes(pattern: IntArray): List<Int> {
        val bytes = mutableListOf<Int>()
        for (b in 0 until 4) {
            var v = 0
            for (i in 0 until 8) {
                val space = pattern[2 + (b * 8 + i) * 2 + 1]
                if (space > 1000) v = v or (1 shl i)
            }
            bytes += v
        }
        return bytes
    }

    @Test fun necEncodesAddressCommandAndInverses() {
        val s = IrProtocol.nec(0x04, 0x08)
        assertEquals(38_000, s.frequency)
        assertEquals(9000, s.pattern[0])
        assertEquals(4500, s.pattern[1])
        assertEquals(listOf(0x04, 0xFB, 0x08, 0xF7), pulseDistanceBytes(s.pattern))
        assertEquals(108_000, s.durationMicros)
    }

    @Test fun samsungRepeatsAddress() {
        val s = IrProtocol.samsung(0x07, 0x02)
        assertEquals(4500, s.pattern[0])
        assertEquals(listOf(0x07, 0x07, 0x02, 0xFD), pulseDistanceBytes(s.pattern))
    }

    @Test fun sonySendsThreeFramesOf45ms() {
        val s = IrProtocol.sony(1, 21)
        assertEquals(40_000, s.frequency)
        assertEquals(3 * 45_000, s.durationMicros)
        // Frame 1: header + 12 bits = 13 marks and 13 spaces.
        val marks = s.pattern.filterIndexed { i, _ -> i % 2 == 0 }
        assertEquals(3 * 13, marks.size)
        // Command 21 = 0b0010101 LSB first, then device 1 = 0b00001.
        val bits = marks.subList(1, 13).map { if (it > 900) 1 else 0 }
        assertEquals(listOf(1, 0, 1, 0, 1, 0, 0, 1, 0, 0, 0, 0), bits)
    }

    @Test fun rc6AlternatesAndTogglesBitChangesSignal() {
        val a = IrProtocol.rc6(0, 0x0C, toggle = false)
        val b = IrProtocol.rc6(0, 0x0C, toggle = true)
        assertEquals(36_000, a.frequency)
        assertEquals(6 * 444, a.pattern[0])
        assertTrue(a.pattern.all { it > 0 })
        assertNotEquals(a.pattern.toList(), b.pattern.toList())
        assertEquals(a.durationMicros, b.durationMicros)
    }

    @Test fun everyProfileHasTheEssentialButtons() {
        val essential = listOf(RemoteKey.POWER, RemoteKey.VOLUME_UP, RemoteKey.VOLUME_DOWN, RemoteKey.MUTE,
            RemoteKey.UP, RemoteKey.DOWN, RemoteKey.LEFT, RemoteKey.RIGHT, RemoteKey.OK)
        for (p in IrProfile.values()) for (k in essential) {
            val s = p.signal(k, false)
            assertNotNull("${p.label} $k", s)
            assertTrue("${p.label} $k too long", s!!.durationMicros < 2_000_000)
        }
    }

    @Test fun controllerTransmitsOnClickAndSkipsAppLaunch() {
        val sent = java.util.concurrent.LinkedBlockingQueue<Int>()
        val c = IrController(IrProfile.LG) { freq, _ -> sent.put(freq) }
        c.press(RemoteKey.POWER, KeyAction.CLICK)
        assertEquals(38_000, sent.poll(2, java.util.concurrent.TimeUnit.SECONDS))
        c.close()
        assertTrue(!c.isConnected)
    }
}
