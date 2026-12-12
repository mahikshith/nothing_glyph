package com.dotforge.device

import org.junit.Assert.*
import org.junit.Test

class ResampleTest {
    private val big = DeviceProfile.Phone3
    private val small = DeviceProfile.Phone4aPro

    @Test fun fullFrameStaysFull() {
        val full = Frame.blank(big).fill(255).pixels
        val out = Resample.adapt(full, big, small)
        assertEquals(169, out.size)
        for (c in 0 until 169) assertEquals(if (small.mask[c]) 255 else 0, out[c])
    }

    @Test fun blankStaysBlank() {
        assertTrue(Resample.adapt(IntArray(625), big, small).all { it == 0 })
    }

    @Test fun nothingLitOutsideMask() {
        val noise = IntArray(625) { if (big.mask[it]) (it * 37) % 256 else 0 }
        val out = Resample.adapt(noise, big, small)
        for (c in 0 until 169) if (!small.mask[c]) assertEquals(0, out[c])
    }

    @Test fun thinLineSurvivesDownscale() {
        val f = Frame.blank(big)
        for (x in 0 until 25) f[x, 12] = 255
        val out = Resample.adapt(f.pixels, big, small)
        val lit = (0 until 13).count { x -> out[6 * 13 + x] >= 180 }
        assertEquals(13, lit)
    }

    @Test fun sameProfileIsCopy() {
        val px = IntArray(625) { if (big.mask[it]) 9 else 0 }
        val out = Resample.adapt(px, big, big)
        assertArrayEquals(px, out)
        assertNotSame(px, out)
    }

    @Test fun upscaleFillsLargerGrid() {
        val full = Frame.blank(small).fill(200).pixels
        val out = Resample.adapt(full, small, big)
        for (c in 0 until 625) assertEquals(if (big.mask[c]) 200 else 0, out[c])
    }

    @Test fun animationKeepsDurations() {
        val a = Effects.pulse(big)
        val b = Resample.adapt(a, small)
        assertSame(small, b.profile)
        assertEquals(a.frames.map { it.durationMs }, b.frames.map { it.durationMs })
    }

    @Test fun toProfilePassesThroughAndRejectsUnknown() {
        val px = IntArray(169)
        assertSame(px, Resample.toProfile(px, small))
        assertEquals(169, Resample.toProfile(IntArray(625), small).size)
        assertThrows(IllegalArgumentException::class.java) { Resample.toProfile(IntArray(10), small) }
    }
}
