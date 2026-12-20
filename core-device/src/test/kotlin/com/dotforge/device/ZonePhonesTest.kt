package com.dotforge.device

import org.junit.Assert.*
import org.junit.Test

class ZonePhonesTest {
    private val phones = DeviceProfiles.zonePhones

    @Test fun channelCountsMatchTheSdk() {
        val expected = mapOf("phone1" to 15, "phone2" to 33, "phone2a" to 26, "phone2aplus" to 26, "phone3a" to 36, "phone4a" to 6, "phone4b" to 4)
        for (p in phones) assertEquals(p.id, expected.getValue(p.id), p.zones!!.channelCount)
    }

    @Test fun zonePhonesDrawOnThePhone3Canvas() {
        for (p in phones) {
            assertEquals(25, p.size); assertEquals(489, p.ledCount)
            assertFalse(p.isCompact); assertFalse(p.hasGlyphTouch); assertFalse(p.hasToys); assertTrue(p.isZone)
        }
        for (p in DeviceProfiles.matrices) { assertFalse(p.isZone); assertTrue(p.hasToys) }
    }

    @Test fun regionsAreDisjointAndEveryLightOwnsCells() {
        for (p in phones) {
            val regions = p.zones!!.regions(p)
            val seen = HashSet<Int>()
            regions.forEachIndexed { ch, cells ->
                assertTrue("${p.id} ${p.zones!!.zones[ch].name} has no cells", cells.isNotEmpty())
                for (c in cells) { assertTrue(p.mask[c]); assertTrue("${p.id} cell $c twice", seen.add(c)) }
            }
        }
    }

    @Test fun paintingOneLightReadsBackAsOnlyThatLight() {
        for (p in phones) {
            val z = p.zones!!
            for (ch in 0 until z.channelCount) {
                val f = IntArray(p.cellCount)
                z.paint(f, p, ch, 200)
                val v = z.project(f, p)
                for (o in v.indices) assertEquals("${p.id} light $ch -> $o", if (o == ch) 200 else 0, v[o])
            }
            val values = IntArray(z.channelCount) { 1 + (it * 37) % 255 }
            assertArrayEquals(p.id, values, z.project(z.frameOf(values, p), p))
        }
    }

    @Test fun aRingProgressFillsTheProgressStripInOrder() {
        for (p in phones) {
            val z = p.zones!!
            val ring = p.ring
            for (k in 1..4) {
                val f = IntArray(p.cellCount)
                val lit = ring.size * k / 4
                for (i in 0 until lit) f[ring[i]] = 255
                val v = z.project(f, p)
                val strip = z.progress.map { v[it] }
                val on = strip.count { it > 0 }
                // about k quarters of the strip, lit from its start with no gaps
                assertTrue("${p.id} $k/4 lit $on of ${strip.size}", kotlin.math.abs(on - strip.size * k / 4) <= 1)
                assertTrue(p.id, strip.take(on).all { it > 0 })
            }
        }
    }

    @Test fun aFrameOnUnownedCellsLightsEverything() {
        for (p in phones) {
            val z = p.zones!!
            val owners = z.owners(p)
            val free = p.ledCells.firstOrNull { owners[it] == -1 } ?: continue
            val f = IntArray(p.cellCount).also { it[free] = 120 }
            assertTrue(p.id, z.project(f, p).all { it == 120 })
            assertTrue(p.id, z.project(IntArray(p.cellCount), p).all { it == 0 })
        }
    }

    @Test fun detectionByModelFollowsTheSdk() {
        assertSame(DeviceProfile.Phone1, DeviceProfiles.forModel("A063"))
        assertSame(DeviceProfile.Phone2, DeviceProfiles.forModel("A065"))
        assertSame(DeviceProfile.Phone2, DeviceProfiles.forModel("AIN065"))
        assertSame(DeviceProfile.Phone2a, DeviceProfiles.forModel("A142"))
        assertSame(DeviceProfile.Phone2aPlus, DeviceProfiles.forModel("A142P"))
        assertSame(DeviceProfile.Phone3a, DeviceProfiles.forModel("A059"))
        assertSame(DeviceProfile.Phone3a, DeviceProfiles.forModel("A059P"))
        assertSame(DeviceProfile.Phone4a, DeviceProfiles.forModel("A069"))
        assertSame(DeviceProfile.Phone4aPro, DeviceProfiles.forModel("A069P"))
        assertSame(DeviceProfile.Phone4b, DeviceProfiles.forModel("A009P"))
        assertSame(DeviceProfile.Phone3, DeviceProfiles.forModel("A024"))
        assertNull(DeviceProfiles.forModel("A001")) // (3a) Lite: one light, not in the SDK
        // frame-size lookups never land on a zone phone
        assertSame(DeviceProfile.Phone3, DeviceProfiles.forCellCount(625))
        assertSame(DeviceProfile.Phone3, DeviceProfiles.forMatrixLength(25))
        assertSame(DeviceProfile.Phone3a, DeviceProfiles.forChannelCount(36))
        assertEquals(DeviceProfiles.all.size, DeviceProfiles.all.map { it.id }.toSet().size)
    }

    @Test fun hitFindsTheLightUnderAPoint() {
        val z = ZoneLayout.Phone4a
        assertEquals(0, z.hit(6f, 6f))
        assertEquals(5, z.hit(6f, 5 * 13.2f + 6f))
        assertEquals(-1, ZoneLayout.Phone1.hit(91f, 230f)) // the middle of the C ring is empty
        assertEquals(6, ZoneLayout.Phone1.hit(91f, 368f))
    }

    @Test fun theEditorKeepsFramesAsLightLevels() {
        val p = DeviceProfile.Phone2a
        val z = p.zones!!
        // a picture opened on the phone becomes what its lights show: nothing left between the lights
        val picture = IntArray(p.cellCount).also { f -> for (c in p.ledCells) if (c % 3 == 0) f[c] = 200 }
        val doc = EditorDoc(p, Animation(p, listOf(AnimFrame(Frame(p, picture), 100))))
        val owners = z.owners(p)
        assertTrue(doc.current.indices.all { owners[it] >= 0 || doc.current[it] == 0 })
        assertArrayEquals(z.project(picture, p), z.project(doc.current, p))
        // invert works on the light levels, so a dark light comes on and a lit one goes out
        val one = EditorDoc(p, Animation(p, listOf(AnimFrame(Frame(p, z.frameOf(IntArray(z.channelCount).also { it[0] = 255 }, p)), 100))))
        one.change(FrameOp.INVERT, all = false)
        val v = z.project(one.current, p)
        assertEquals(0, v[0]); assertTrue((1 until z.channelCount).all { v[it] == 255 })
        // a matrix phone's frames are left as drawn
        val m = EditorDoc(DeviceProfile.Phone3, Animation(DeviceProfile.Phone3, listOf(AnimFrame(Frame(DeviceProfile.Phone3, picture), 100))))
        assertArrayEquals(picture, m.current)
    }
}
