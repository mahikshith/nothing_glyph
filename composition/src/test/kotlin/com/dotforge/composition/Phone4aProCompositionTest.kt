package com.dotforge.composition

import com.dotforge.device.DeviceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every composition frame maker works on the Phone (4a) Pro's 13x13 matrix. */
class Phone4aProCompositionTest {
    private val p = DeviceProfile.Phone4aPro

    /** Entries that hold matrix rows (not zone maps, cell lists or tag bytes). */
    private fun isRows(name: String) = !name.startsWith("zones:") && !name.startsWith("cells:") && name != "ringtone:comments"

    @Test fun everythingRendersOnTheFourAPro() {
        val phone3 = CompositionCatalog.entries(DeviceProfile.Phone3).associate { it.name to it.rows }
        val problems = ArrayList<String>()
        for (e in CompositionCatalog.entries(p)) {
            val rows = try { e.rows() } catch (t: Throwable) { problems += "${e.name}: threw $t"; continue }
            if (e.name.startsWith("cells:")) {
                val cells = rows.single()
                if (cells.any { it !in 0 until p.cellCount || !p.mask[it] }) problems += "${e.name}: cell outside the mask"
                if (cells.isEmpty()) problems += "${e.name}: no cells"
                continue
            }
            if (!isRows(e.name)) continue
            val max = if (e.name.startsWith("vis:")) 255 else GlyphAuthor.MAX
            for ((i, r) in rows.withIndex()) {
                if (r.size != p.cellCount) { problems += "${e.name}[$i]: ${r.size} cells"; break }
                val outside = r.indices.count { r[it] != 0 && !p.mask[it] }
                if (outside > 0) { problems += "${e.name}[$i]: $outside lit outside the mask"; break }
                if (r.any { it !in 0..max }) { problems += "${e.name}[$i]: value out of range"; break }
            }
            val lit3 = phone3.getValue(e.name)().any { r -> r.any { it > 0 } }
            if (lit3 && rows.none { r -> r.any { it > 0 } }) problems += "${e.name}: blank on the 4a Pro"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun barsStayBarsOnThirteenColumns() {
        val frame = VisualiserRenderer.frame(FloatArray(SpectrumBands.BANDS) { 0.6f }, VisualStyle.BARS, p)
        val litColumns = (0 until p.size).filter { x -> (0 until p.size).any { y -> frame[y * p.size + x] > 0 } }
        assertTrue("lit columns $litColumns", litColumns.size >= 5)
        // a dark column between bars
        assertTrue(litColumns.zipWithNext().all { (a, b) -> b - a >= 2 })
    }

    @Test fun phone3LightsAreFittedToTheFourAPro() {
        val full = List(3) { IntArray(DeviceProfile.Phone3.cellCount) { GlyphAuthor.MAX } }
        val kept = RingtoneConverter.keep(full, p)
        for (r in kept) {
            assertEquals(p.cellCount, r.size)
            for (cell in 0 until p.cellCount) assertEquals(if (p.mask[cell]) GlyphAuthor.MAX else 0, r[cell])
        }
        // and the other way: 4a Pro lights on Phone (3)
        val small = List(2) { IntArray(p.cellCount) { 2000 } }
        val big = RingtoneConverter.keep(small, DeviceProfile.Phone3)
        assertTrue(big.all { r -> r.size == DeviceProfile.Phone3.cellCount && DeviceProfile.Phone3.ledCells.all { r[it] > 0 } })
        // a timeline whose imported lights were made on Phone (3)
        val t = Timeline.fromImported(full)
        val rendered = TimelineRenderer.render(t, full, p)
        assertTrue(rendered.all { r -> p.ledCells.all { r[it] == GlyphAuthor.MAX } })
    }

    @Test fun fourAProRingtonesAreRecognised() {
        assertEquals("Phone (4a) Pro", GlyphRingtone.phoneFor(GlyphRingtone.PHONE4A_PRO_COLUMNS))
        assertEquals(p.cellCount, GlyphRingtone.PHONE4A_PRO_COLUMNS)
        val rows = List(4) { IntArray(p.cellCount) { 100 } }
        val kind = ImportKind.of(ComposerInfo(GlyphRingtone.COMPOSER, null, "169cols", null, rows))
        assertTrue(kind is ImportKind.Phone3)
        assertEquals(p, GlyphRingtone.matrixFor(169))
        assertEquals(null, GlyphRingtone.matrixFor(36))
        // zone files still convert
        assertTrue(ImportKind.of(ComposerInfo(GlyphRingtone.COMPOSER, null, "36cols", null, List(2) { IntArray(36) })) is ImportKind.OtherPhone)
    }
}
