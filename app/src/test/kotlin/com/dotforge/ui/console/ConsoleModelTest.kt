package com.dotforge.ui.console

import com.dotforge.device.ConsoleMix
import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import com.dotforge.device.MixMotion
import com.dotforge.device.library.AnimationLibrary
import com.dotforge.device.library.Categories
import com.dotforge.ui.features.Feature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleModelTest {
    @Test fun everyPhoneOpensOnItsOwnPresets() {
        for (p in DeviceProfiles.all) {
            val cats = ConsoleModel.categories(p)
            assertEquals(p.id, AnimationLibrary.presetCategory(p), cats.first())
            assertFalse(p.id, Categories.Featured in cats)
            cats.forEach { assertTrue("${p.id} ${it.id}", AnimationLibrary.itemsOn(it, p).isNotEmpty()) }
        }
    }

    @Test fun zonePhonesOpenOnLightPatterns() {
        assertEquals(Categories.Lights, ConsoleModel.categories(DeviceProfile.Phone2a).first())
        assertEquals(Categories.Presets, ConsoleModel.categories(DeviceProfile.Phone3).first())
    }

    @Test fun everyPhoneHasBasesToMix() {
        for (p in DeviceProfiles.all) {
            val b = ConsoleModel.bases(p)
            assertTrue(p.id, b.isNotEmpty())
            assertEquals(p.id, b.size, b.map { it.id }.toSet().size)
        }
    }

    @Test fun toysOnlyWhereThePhoneHasThem() {
        assertTrue(Feature.TOYS in ConsoleModel.features(DeviceProfile.Phone3))
        assertTrue(Feature.TOYS in ConsoleModel.features(DeviceProfile.Phone4aPro))
        for (p in DeviceProfiles.zonePhones) assertFalse(p.id, Feature.TOYS in ConsoleModel.features(p))
    }

    @Test fun countsAreTwoDigits() {
        assertEquals("01/09", ConsoleModel.count(0, 9))
        assertEquals("12/12", ConsoleModel.count(11, 12))
        assertEquals("00/00", ConsoleModel.count(0, 0))
    }

    @Test fun aSavedMixIsNamedForItsBaseAndMotion() {
        val p = DeviceProfile.Phone3
        val base = ConsoleModel.bases(p).first()
        val a = ConsoleMix(MixMotion.SPIN).render(base.load(p))
        val d = ConsoleModel.design(base.name, ConsoleMix(MixMotion.SPIN), a)
        assertEquals("${base.name} · Spin".take(40), d.name)
        assertTrue(d.animated)
        assertEquals(base.name.take(40), ConsoleModel.design(base.name, ConsoleMix(), base.load(p)).name)
    }
}
