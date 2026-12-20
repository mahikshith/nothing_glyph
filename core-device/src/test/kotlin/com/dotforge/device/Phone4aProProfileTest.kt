package com.dotforge.device

import org.junit.Assert.*
import org.junit.Test

class Phone4aProProfileTest {
    private val p = DeviceProfile.Phone4aPro

    @Test fun maskHas137LedsInNothingsRowPattern() {
        assertEquals(169, p.cellCount)
        assertEquals(137, p.ledCount)
        val rows = (0 until 13).map { y -> (0 until 13).count { x -> p.isActive(x, y) } }
        assertEquals(listOf(5, 9, 11, 11, 13, 13, 13, 13, 13, 11, 11, 9, 5), rows)
        assertTrue(p.isActive(4, 0)); assertTrue(p.isActive(8, 0)); assertFalse(p.isActive(3, 0))
        assertFalse(p.isActive(0, 0))
    }

    @Test fun maskIsSymmetric() {
        for (y in 0 until 13) for (x in 0 until 13) {
            assertEquals(p.isActive(x, y), p.isActive(12 - x, y))
            assertEquals(p.isActive(x, y), p.isActive(y, x))
        }
    }

    @Test fun ringClosesAndStartsAtTwelve() {
        val ring = p.ring
        assertEquals(p.index(6, 0), ring.first())
        assertEquals(ring.size, ring.toSet().size)
        for (i in ring.indices) {
            val a = ring[i]; val b = ring[(i + 1) % ring.size]
            assertTrue("gap at $i", Math.abs(a % 13 - b % 13) <= 1 && Math.abs(a / 13 - b / 13) <= 1)
        }
    }

    @Test fun realLedRoundTrip() {
        val frame = IntArray(169) { if (p.mask[it]) (it * 5) % 256 else 0 }
        assertArrayEquals(frame, p.fromRealLeds(p.toRealLeds(frame)))
    }

    @Test fun capabilitiesMatchSdkDocs() {
        assertEquals("A069P", p.sdkDevice)
        assertFalse(p.hasGlyphTouch)
        assertTrue(p.aodToysOnly)
        assertEquals("A024", DeviceProfile.Phone3.sdkDevice)
        assertTrue(DeviceProfile.Phone3.hasGlyphTouch)
        assertFalse(DeviceProfile.Phone3.aodToysOnly)
    }

    @Test fun detectionByModel() {
        assertSame(DeviceProfile.Phone4aPro, DeviceProfiles.forModel("A069P"))
        assertSame(DeviceProfile.Phone3, DeviceProfiles.forModel("A024"))
        assertSame(DeviceProfile.Phone4a, DeviceProfiles.forModel("A069")) // plain Phone (4a): Glyph Bar, not the matrix
        assertSame(DeviceProfile.Phone2a, DeviceProfiles.forModel("A142"))
        assertNull(DeviceProfiles.forModel(null))
        assertSame(DeviceProfile.Phone4aPro, DeviceProfiles.forCellCount(169))
        assertSame(DeviceProfile.Phone3, DeviceProfiles.forMatrixLength(25))
        assertSame(DeviceProfile.Phone4aPro, DeviceProfiles.byId("phone4apro"))
    }
}
