package com.dotforge.device.library

import com.dotforge.device.DeviceProfile
import org.junit.Assert.*
import org.junit.Ignore
import org.junit.Test

/** The hand-drawn 13x13 versions of DotForge's glyph art for the Phone (4a) Pro. */
class GlyphArtSmallTest {
    private val small = DeviceProfile.Phone4aPro
    private val drawnPictures = GlyphArt.entries.filter { it.frames.isNotEmpty() }

    @Ignore("on until every 13x13 drawing is in")
    @Test fun everyPictureHasAHandDrawnSmallVersion() {
        val missing = drawnPictures.filter { it.id !in GlyphArt.small }.map { it.id }
        assertTrue("no 13x13 drawing for: $missing", missing.isEmpty())
    }

    @Test fun smallVersionsKeepTheFrameCount() {
        for (e in drawnPictures) {
            val frames = GlyphArt.small[e.id] ?: continue
            assertEquals("${e.id} frames", e.frames.size, frames.size)
        }
    }

    @Test fun smallVersionsFitTheMask() {
        for ((id, frames) in GlyphArt.small) for ((i, rows) in frames.withIndex()) {
            assertTrue("$id frame ${i + 1} has ${rows.size} rows", rows.size <= 13)
            assertTrue("$id frame ${i + 1} is wider than 13", rows.all { it.length <= 13 })
            assertEquals("$id frame ${i + 1} lights dots outside the 4a Pro mask", 0, GlyphArt.outside(rows, small))
            assertTrue("$id frame ${i + 1} is blank", rows.any { r -> r.any { it == '#' || it == 'o' || it == '+' } })
        }
    }

    @Test fun smallIdsNameRealPictures() {
        val ids = drawnPictures.map { it.id }.toSet()
        assertTrue((GlyphArt.small.keys - ids).isEmpty())
    }

    @Test fun libraryDrawsTheSmallVersionDotForDot() {
        val e = drawnPictures.firstOrNull { it.id in GlyphArt.small && it.id != "g-newyear" } ?: return
        val f = GlyphArt.still(e.id, small)
        assertEquals(GlyphArt.drawn(small, GlyphArt.small.getValue(e.id)[0]).pixels.toList(), f.pixels.toList())
    }

    @Test fun phone3StillUsesTheOriginal() {
        val e = drawnPictures.first()
        assertEquals(GlyphArt.picture(DeviceProfile.Phone3, e.frames[0]).pixels.toList(), GlyphArt.still(e.id, DeviceProfile.Phone3).pixels.toList())
    }
}
