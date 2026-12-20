package com.dotforge.device

import com.dotforge.device.library.AnimationLibrary
import com.dotforge.device.library.Categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleMixTest {
    private fun base(p: DeviceProfile) = AnimationLibrary.itemsOn(AnimationLibrary.presetCategory(p), p).first().load(p)

    @Test fun asMadeAtFullKeepsTheBase() {
        val b = base(DeviceProfile.Phone3)
        val out = ConsoleMix().render(b)
        assertEquals(b.frames.size, out.frames.size)
        b.frames.zip(out.frames).forEach { (x, y) ->
            assertTrue(x.frame.pixels.contentEquals(y.frame.pixels))
            assertEquals(x.durationMs, y.durationMs)
        }
    }

    @Test fun speedHalvesAndDoublesFrameTimes() {
        val b = base(DeviceProfile.Phone3)
        val fast = ConsoleMix(speed = 2f).render(b)
        val slow = ConsoleMix(speed = 0.5f).render(b)
        assertTrue(fast.totalMs < b.totalMs)
        assertTrue(slow.totalMs > b.totalMs)
    }

    @Test fun levelDimsEveryDot() {
        val b = base(DeviceProfile.Phone3)
        val dim = ConsoleMix(level = 0.5f).render(b)
        b.frames.zip(dim.frames).forEach { (x, y) ->
            x.frame.pixels.indices.forEach { i -> assertTrue(y.frame.pixels[i] <= x.frame.pixels[i]) }
        }
        assertTrue(dim.frames.any { f -> f.frame.pixels.any { it in 1..200 } })
    }

    @Test fun everyMotionMakesFramesOnEveryPhone() {
        for (p in DeviceProfiles.all) for (m in MixMotion.entries) {
            val out = ConsoleMix(m).render(base(p))
            assertTrue("${p.id} $m", out.frames.isNotEmpty())
            assertEquals(p.cellCount, out.profile.cellCount)
            out.frames.forEach { assertEquals(p.cellCount, it.frame.pixels.size) }
        }
    }

    @Test fun readoutNamesMotionSpeedAndLevel() {
        assertEquals("PULSE · 1.5× · 80%", ConsoleMix(MixMotion.PULSE, 1.5f, 0.8f).readout)
        assertEquals("AS MADE · 1× · 100%", ConsoleMix().readout)
    }

    @Test fun featuredListsSomethingOnEveryPhone() {
        for (p in DeviceProfiles.all) assertTrue(p.id, AnimationLibrary.itemsOn(AnimationLibrary.presetCategory(p), p).isNotEmpty())
        assertTrue(AnimationLibrary.itemsOn(Categories.Featured, DeviceProfile.Phone3).isNotEmpty())
    }
}
