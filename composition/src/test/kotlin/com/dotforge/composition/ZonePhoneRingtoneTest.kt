package com.dotforge.composition

import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import org.junit.Assert.*
import org.junit.Test

class ZonePhoneRingtoneTest {
    @Test fun aRingtoneMadeForThisPhonePlaysEachLightAsMade() {
        for (p in DeviceProfiles.zonePhones) {
            val n = p.zones!!.channelCount
            val rows = List(4) { r -> IntArray(n) { ch -> if ((ch + r) % 3 == 0) GlyphAuthor.MAX else 0 } }
            for (layout in ConvertLayout.entries) {
                val out = RingtoneConverter.convert(rows, layout, p)
                // and saved for this phone it gives back the same light tracks
                if (GlyphRingtone.composerFor(p) != null) assertEquals(p.id, rows.map { it.toList() }, GlyphRingtone.forPhone(out, p).map { it.toList() })
                val lights = out.map { row -> p.zones!!.project(IntArray(row.size) { GlyphAuthor.toLevel(row[it]) }, p) }
                for (r in rows.indices) for (ch in 0 until n) assertEquals("${p.id} $layout", if (rows[r][ch] > 0) 255 else 0, lights[r][ch])
            }
        }
    }

    @Test fun eachPhoneGetsTheTagsItsOsTakes() {
        fun tags(p: DeviceProfile, cols: Int) = GlyphRingtone.comments("t", listOf(IntArray(cols)), phone = p).toMap()
        assertEquals("v1-Spacewar Glyph Composer", tags(DeviceProfile.Phone1, 15)["COMPOSER"])
        assertEquals("5cols", tags(DeviceProfile.Phone1, 15)["CUSTOM2"])
        assertEquals("v1-Pong Glyph Composer", tags(DeviceProfile.Phone2, 33)["COMPOSER"])
        assertEquals("v1-Pacman Glyph Composer", tags(DeviceProfile.Phone2a, 26)["COMPOSER"])
        assertEquals("v1-PacmanPro Glyph Composer", tags(DeviceProfile.Phone2aPlus, 26)["COMPOSER"])
        assertEquals("v1-Asteroids Glyph Composer", tags(DeviceProfile.Phone3a, 36)["COMPOSER"])
        assertEquals("36cols", tags(DeviceProfile.Phone3a, 36)["CUSTOM2"])
        assertEquals("v1-Frogger Glyph Composer", tags(DeviceProfile.Phone4a, 6)["COMPOSER"])
        assertEquals("v1-FroggerPro Glyph Composer", tags(DeviceProfile.Phone4aPro, 169)["COMPOSER"])
        assertEquals(GlyphRingtone.COMPOSER, tags(DeviceProfile.Phone3, 625)["COMPOSER"])
        assertEquals("625cols", tags(DeviceProfile.Phone3, 625)["CUSTOM2"])
        // Phone (4b)'s tag isn't known: its rows stay canvas rows, tagged as Phone (3)'s
        assertNull(GlyphRingtone.composerFor(DeviceProfile.Phone4b))
        val canvas = listOf(IntArray(625))
        assertSame(canvas, GlyphRingtone.forPhone(canvas, DeviceProfile.Phone4b))
        assertEquals(15, GlyphRingtone.forPhone(canvas, DeviceProfile.Phone1).first().size)
        assertSame(canvas, GlyphRingtone.forPhone(canvas, DeviceProfile.Phone3))
    }
}
