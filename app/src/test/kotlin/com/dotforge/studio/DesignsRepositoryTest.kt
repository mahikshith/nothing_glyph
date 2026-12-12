package com.dotforge.studio

import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Effects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule as JUnitRule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesignsRepositoryTest {
    @get:JUnitRule val tmp = TemporaryFolder()
    private val p = DeviceProfile.Phone3

    @Test fun savedDesignsAreNewestFirstAndPersist() {
        val file = tmp.root.resolve("designs.json")
        val repo = DesignsRepository(p, file)
        val a = Design(name = repo.nextName(), animated = false, frames = Effects.flash(p, 1).toMuseumJson())
        repo.save(a)
        val b = Design(name = repo.nextName(), animated = true, frames = Effects.pulse(p).toMuseumJson())
        repo.save(b)
        repo.save(a.copy(name = "Renamed"))

        val reloaded = DesignsRepository(p, file)
        assertEquals(listOf("Renamed", "Design 2"), reloaded.designs.value.map { it.name })
        assertEquals(Effects.pulse(p).frames.size, reloaded.animation(reloaded.get(b.id)!!)!!.frames.size)
        reloaded.delete(a.id)
        assertEquals(listOf(b.id), DesignsRepository(p, file).designs.value.map { it.id })
    }

    @Test fun oldStudioAnimationBecomesTheFirstDesign() {
        val legacy = tmp.root.resolve("studio_current.json").apply { writeText(Effects.pulse(p).toMuseumJson()) }
        val repo = DesignsRepository(p, tmp.root.resolve("designs.json"), legacy)
        val d = repo.designs.value.single()
        assertEquals("My design", d.name)
        assertEquals(true, d.animated)
        assertFalse(legacy.exists())
    }

    @Test fun aDesignFromAnotherPhoneIsAdaptedOnLoadAndKeptAsSaved() {
        val file = tmp.root.resolve("designs.json")
        // saved on a Phone (3) (489 LEDs a frame), as a backup restored on a (4a) Pro brings it
        val saved = Design(name = "Pulse", animated = true, frames = Effects.pulse(p).toMuseumJson())
        DesignsRepository(p, file).save(saved)
        val before = file.readText()

        val pro = DeviceProfile.Phone4aPro
        val repo = DesignsRepository(pro, file)
        val anim = repo.animation(repo.get(saved.id)!!)!!
        assertEquals(pro, anim.profile)
        assertEquals(Effects.pulse(p).frames.size, anim.frames.size)
        assertEquals(Effects.pulse(p).frames.map { it.durationMs }, anim.frames.map { it.durationMs })
        assertTrue(anim.frames.any { f -> f.frame.pixels.any { it > 0 } })
        // nothing is rewritten: the Phone (3) frames stay as they were saved
        assertEquals(before, file.readText())
        assertEquals(saved.frames, repo.get(saved.id)!!.frames)

        // and the other way: a (4a) Pro design plays on a Phone (3)
        val small = Effects.pulse(pro).toMuseumJson()
        assertEquals(p, parseFrames(p, small).profile)
        assertEquals(p.cellCount, parseFrames(p, small).frames.first().frame.pixels.size)
        // frames for this phone are read as they are
        val own = Effects.pulse(p).toMuseumJson()
        assertEquals(Animation.fromMuseumJson(p, own).frames.map { it.frame.pixels.toList() }, parseFrames(p, own).frames.map { it.frame.pixels.toList() })
        // a size no phone has can't be read
        assertNull(repo.frames("""{"version":1,"frames":[{"duration":100,"values":[1,2,3]}]}"""))
    }
}
