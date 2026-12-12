package com.dotforge.ui

import com.dotforge.device.AnimFrame
import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Frame
import com.dotforge.ui.design.PhoneGrid
import com.dotforge.ui.editor.MAX_ZOOM
import com.dotforge.ui.editor.maxZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The UI's grid helpers: frames of the other phone's size are redrawn, the same size is left alone. */
class PhoneGridTest {
    private val p3 = DeviceProfile.Phone3
    private val p4 = DeviceProfile.Phone4aPro

    @Test fun sameSizeIsTheSameArray() {
        val px = Frame.blank(p3).fill(200).pixels
        assertSame(px, PhoneGrid.fit(px, p3, p3))
        val small = Frame.blank(p4).fill(200).pixels
        assertSame(small, PhoneGrid.fit(small, p4, p4))
    }

    @Test fun otherSizeIsResampled() {
        val full = Frame.blank(p3).fill(255).pixels
        val down = PhoneGrid.fit(full, p3, p4)!!
        assertEquals(p4.cellCount, down.size)
        for (c in p4.ledCells) assertEquals(255, down[c])
        val up = PhoneGrid.fit(Frame.blank(p4).fill(255).pixels, p4, p3)!!
        assertEquals(p3.cellCount, up.size)
        for (c in p3.ledCells) assertEquals(255, up[c])
    }

    @Test fun aFrameDeclaredWrongIsReadByItsLength() {
        // a Phone (3) frame handed over as a (4a) Pro one is still drawn on the (4a) Pro's grid
        val out = PhoneGrid.fit(Frame.blank(p3).fill(255).pixels, p4, p4)!!
        assertEquals(p4.cellCount, out.size)
        assertNull(PhoneGrid.fit(IntArray(7), p4, p4))
        assertNull(PhoneGrid.fit(null, p4, p4))
    }

    @Test fun museumJsonFromTheOtherPhoneIsRedrawn() {
        val a = Animation(p3, listOf(AnimFrame(Frame.blank(p3).fill(255), 500), AnimFrame(Frame.blank(p3), 250)))
        val read = PhoneGrid.museum(a.toMuseumJson(), p4)
        assertNotNull(read)
        assertSame(p4, read!!.profile)
        assertEquals(listOf(500, 250), read.frames.map { it.durationMs })
        assertTrue(read.frames[0].frame.pixels.any { it > 0 })
        assertNull(PhoneGrid.museum("not json", p4))
    }

    @Test fun gridAndPhoneNames() {
        assertEquals("25×25", PhoneGrid.grid(p3))
        assertEquals("13×13", PhoneGrid.grid(p4))
        assertEquals("Phone (3)", PhoneGrid.phone(p3))
        assertEquals("Phone (4a) Pro", PhoneGrid.phone(p4))
    }

    @Test fun toySummariesLoseTheirPressLinesWithoutAGlyphButton() {
        assertEquals("Big dot clock, works on AOD.", withoutPresses("Big dot clock, works on AOD. Long press: date."))
        assertEquals("Snake.", withoutPresses("Snake. Press: turn right. Long press: turn left."))
        assertEquals("Shake the phone to roll.", withoutPresses("Press the Glyph Button or shake the phone to roll."))
        assertEquals("One dot for every 10 minutes of screen time today.", withoutPresses("One dot for every 10 minutes of screen time today."))
    }

    @Test fun pinchZoomStopsAtAboutTheSameDotSize() {
        assertEquals(MAX_ZOOM, maxZoom(p3.size), 0f)
        assertTrue(maxZoom(p4.size) in 1.5f..2f)
    }
}
