package com.dotforge.device.library

import com.dotforge.device.AlertEffects
import com.dotforge.device.DeviceProfile
import com.dotforge.device.GlyphLibrary
import com.dotforge.live.LiveRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The generators, originals and built-in pictures draw at the 4a Pro's 13 x 13 themselves, not shrunk. */
class NativeSmallTest {
    private val small = DeviceProfile.Phone4aPro
    private val big = DeviceProfile.Phone3

    /** The same number of frames, so the same rhythm, as on Phone (3). */
    @Test fun frameCountsMatch() {
        // (scrolling text runs as long as its text takes to cross the matrix, which is narrower here)
        val scrolling = setOf("orig-marquee", "orig-marquee-big", "orig-wavy-text")
        val off = (Generators.items + Originals.items).filter { it.id !in scrolling }.filter { it.load(big).frames.size != it.load(small).frames.size }
            .map { "${it.id} ${it.load(big).frames.size}/${it.load(small).frames.size}" }
        assertTrue(off.joinToString(), off.isEmpty())
    }

    @Test fun generatorsAndOriginalsDrawNatively() {
        for (item in Generators.items + Originals.items) {
            assertTrue("${item.id} draws on the 4a Pro", item.drawsOn(small))
            val frames = item.load(small).frames
            assertTrue("${item.id} is never blank throughout", frames.any { f -> f.frame.pixels.any { it > 0 } })
            for ((i, f) in frames.withIndex()) {
                assertEquals("${item.id} frame $i grid", small.cellCount, f.frame.pixels.size)
                for (c in 0 until small.cellCount) if (!small.mask[c]) assertEquals("${item.id} frame $i lights cell $c off the matrix", 0, f.frame.pixels[c])
            }
        }
    }

    @Test fun builtInGlyphsAreDrawnAtTheSmallSize() {
        for (g in GlyphLibrary.all) {
            val frames = g.animation(small).frames
            assertTrue("${g.id} is not blank", frames.any { f -> f.frame.pixels.any { it > 0 } })
            for (f in frames) for (c in 0 until small.cellCount) if (!small.mask[c]) assertEquals("${g.id} off the matrix", 0, f.frame.pixels[c])
        }
        // still glyphs are on/off pictures, not grey resampling smudges
        for (g in GlyphLibrary.all.filter { !it.animated && !it.id.startsWith("digit-") }) {
            assertTrue(g.id, g.still(small).pixels.all { it == 0 || it == 255 })
        }
    }

    @Test fun reminderBellSwingsInsideTheRing() {
        val a = AlertEffects.reminder(small)
        assertEquals(AlertEffects.SWING_FRAMES + 1, a.frames.size)
        val ring = small.ring.toSet()
        val bells = a.frames.map { f -> small.ledCells.filter { it !in ring && f.frame.pixels[it] > 0 }.toSet() }
        assertTrue(bells.all { it.size >= 20 })
        // upright, two tilts and their mirror images
        assertEquals(5, bells.distinct().size)
    }

    @Test fun ringIconsHaveTheirOwnSmallDrawings() {
        for (id in LiveRing.drawn) {
            val f = LiveRing.icon(small, id)!!
            assertTrue(id, LiveRing.clearOfRing(small, f))
            assertTrue("$id is drawn at full size", LiveRing.fullSize(small, id))
        }
    }
}
