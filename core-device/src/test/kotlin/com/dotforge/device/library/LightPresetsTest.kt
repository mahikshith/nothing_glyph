package com.dotforge.device.library

import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import org.junit.Assert.*
import org.junit.Test

class LightPresetsTest {
    @Test fun everyPatternPlaysOnEveryPhone() {
        for (p in DeviceProfiles.all) for (item in LightPresets.items) {
            val a = item.load(p)
            assertTrue("${item.id} on ${p.id}", a.frames.any { f -> f.frame.pixels.any { it > 0 } })
            if (p.isZone) {
                val z = p.zones!!
                // what the phone shows: every frame is exactly a set of light levels
                for (f in a.frames) {
                    val lights = z.project(f.frame.pixels, p)
                    assertArrayEquals("${item.id} on ${p.id}", f.frame.pixels, z.frameOf(lights, p))
                }
            }
        }
    }

    @Test fun patternsFollowEachPhonesOwnLights() {
        val sweep = AnimationLibrary.item("light-sweep")!!
        val a = sweep.load(DeviceProfile.Phone2a).frames[3].frame.pixels
        val b = sweep.load(DeviceProfile.Phone4a).frames[3].frame.pixels
        assertFalse(a.contentEquals(b))
    }

    @Test fun lightPhonesListLightsNotPictures() {
        val p = DeviceProfile.Phone3a
        val presets = AnimationLibrary.itemsOn(AnimationLibrary.presetCategory(p), p)
        assertEquals(LightPresets.items.map { it.id }, presets.map { it.id })
        assertTrue(AnimationLibrary.itemsOn(Categories.Presets, p).isEmpty())
        assertTrue(AnimationLibrary.itemsOn(Categories.Love, p).isEmpty())
        assertTrue(AnimationLibrary.itemsOn(Categories.Text, p).isEmpty())
        assertTrue(AnimationLibrary.itemsOn(Categories.Loaders, p).isNotEmpty())
        // and the matrix phones keep their own presets, without the light patterns
        val m = AnimationLibrary.itemsOn(AnimationLibrary.presetCategory(DeviceProfile.Phone3), DeviceProfile.Phone3)
        assertTrue(m.none { it.id.startsWith("light-") })
        assertTrue(m.isNotEmpty())
        assertTrue(AnimationLibrary.itemsOn(Categories.Lights, DeviceProfile.Phone4aPro).isEmpty())
        for (id in AnimationLibrary.presetHomePicks(p)) assertNotNull(id, AnimationLibrary.item(id))
    }
}
