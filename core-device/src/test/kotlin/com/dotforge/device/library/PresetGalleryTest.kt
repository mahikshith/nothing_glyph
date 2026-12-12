package com.dotforge.device.library

import com.dotforge.device.Animation
import com.dotforge.device.DeviceProfile
import com.dotforge.device.Resample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Presets: a few finished designs, each drawn for both matrix phones. */
class PresetGalleryTest {
    private val profiles = listOf(DeviceProfile.Phone3, DeviceProfile.Phone4aPro)
    private val presets = AnimationLibrary.items(Categories.Presets)

    @Test fun aSmallCuratedSetComesRightAfterFeatured() {
        assertEquals(Categories.Presets, Categories.all[1])
        assertEquals(PresetGallery.items.map { it.id }, presets.map { it.id })
        assertTrue(presets.size in 20..40)
        assertEquals(8, PresetGallery.homePicks.size)
        for (id in PresetGallery.homePicks) assertTrue(id, presets.any { it.id == id })
        assertEquals(presets.size, presets.map { it.name.lowercase() }.toSet().size)
        for (item in presets) assertTrue(item.id, item.id.startsWith("set-") && AnimationLibrary.item(item.id) === item)
    }

    @Test fun everyPresetIsDrawnForEachGridNotShrunk() {
        for (item in presets) {
            assertTrue(item.id, item.drawsOn(DeviceProfile.Phone4aPro))
            val small = item.load(DeviceProfile.Phone4aPro)
            val shrunk = Resample.adapt(item.load(DeviceProfile.Phone3), DeviceProfile.Phone4aPro)
            assertFalse("${item.id} is the 25x25 design resampled", same(small, shrunk))
        }
    }

    @Test fun everyFrameMovesStaysInsideTheMatrixAndIsLit() {
        for (p in profiles) for (item in presets) {
            val a = item.load(p)
            assertEquals(p, a.profile)
            assertTrue("${item.id} on ${p.name} doesn't move", a.frames.size > 1)
            for ((i, f) in a.frames.withIndex()) {
                assertTrue(f.durationMs >= Animation.MIN_FRAME_MS)
                for (cell in 0 until p.cellCount) if (!p.mask[cell]) assertEquals("${item.id} lights outside the matrix", 0, f.frame.pixels[cell])
                assertTrue("${item.id} frame $i on ${p.name} is dark", f.frame.pixels.any { it > 0 })
            }
            assertTrue("${item.id} on ${p.name} is not the same each time", same(a, item.loadUncached(p)))
        }
    }

    @Test fun noTwoPresetsLookAlike() {
        for (p in profiles) {
            val posters = presets.map { AnimationLibrary.thumbnail(it, p).pixels.toList() }
            assertEquals(p.name, posters.size, posters.toSet().size)
        }
    }

    /** With -Pscreens=<folder>, writes every preset's frames as text, to look at them by eye. */
    @Test fun writeTheFramesForReview() {
        val dir = System.getProperty("screens.out") ?: return
        for (p in profiles) {
            val out = StringBuilder()
            for (item in presets) {
                val a = item.load(p)
                out.append("== ${item.name} (${a.frames.size} frames)\n")
                for (i in a.frames.indices step maxOf(1, a.frames.size / 4)) {
                    val f = a.frames[i].frame
                    out.append("-- frame $i\n")
                    for (y in 0 until p.size) out.append((0 until p.size).joinToString("") { x ->
                        if (!p.mask[y * p.size + x]) " " else when (f.pixels[y * p.size + x]) { 0 -> "."; in 1..80 -> "-"; in 81..170 -> "+"; else -> "#" }
                    }).append('\n')
                }
            }
            File(dir, "presets-${p.size}.txt").writeText(out.toString())
        }
    }

    private fun same(a: Animation, b: Animation) =
        a.frames.size == b.frames.size && a.frames.indices.all { a.frames[it].frame.pixels.contentEquals(b.frames[it].frame.pixels) && a.frames[it].durationMs == b.frames[it].durationMs }
}
