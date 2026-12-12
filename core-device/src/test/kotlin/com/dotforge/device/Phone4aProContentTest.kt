package com.dotforge.device

import com.dotforge.device.library.AnimationLibrary
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Everything [ContentCatalog] renders also renders on the Phone (4a) Pro's 13x13 grid: no exception, every frame
 * 169 cells, nothing lit where there is no LED, and lit wherever the Phone (3) version lights anything.
 */
class Phone4aProContentTest {
    private val small = DeviceProfile.Phone4aPro
    private val big = DeviceProfile.Phone3

    @Test fun everythingRendersOnTheFourAPro() {
        val bigLit = ContentCatalog.entries(big).associate { e -> e.name to e.render().any { s -> s.pixels.any { it > 0 } } }
        val problems = ArrayList<String>()
        for (e in ContentCatalog.entries(small)) {
            val shots = try { e.render() } catch (t: Throwable) { problems += "${e.name}: threw $t"; continue }
            if (shots.isEmpty()) { problems += "${e.name}: no frames"; continue }
            shots.forEachIndexed { i, s ->
                if (s.pixels.size != small.cellCount) problems += "${e.name}[$i]: ${s.pixels.size} cells"
                else {
                    val outside = s.pixels.indices.count { s.pixels[it] != 0 && !small.mask[it] }
                    // DotText's raw-cell frames are not masked (callers wrap them in Frame.of), on any grid
                    if (outside > 0 && !e.name.startsWith("dottext:")) problems += "${e.name}[$i]: $outside dots lit outside the mask"
                    if (s.pixels.any { it !in 0..255 }) problems += "${e.name}[$i]: values outside 0-255"
                }
            }
            if (bigLit[e.name] == true && shots.none { s -> s.pixels.any { it > 0 } }) problems += "${e.name}: blank on the 4a Pro, lit on Phone (3)"
        }
        assertTrue("${problems.size} problems:\n" + problems.take(60).joinToString("\n"), problems.isEmpty())
    }

    /** The library's items made from their Phone (3) frames (resampled, or shrunk sprites) are cached per grid and keep their frame times. */
    @Test fun libraryFallbackKeepsTiming() {
        val item = AnimationLibrary.all.first { (!it.drawsOn(small) || it.kind == com.dotforge.device.library.ItemKind.SPRITE) && it.load(big).frames.size > 1 }
        val a = item.load(small)
        val b = item.load(big)
        assertTrue(a.profile === small)
        assertTrue(a.frames.map { it.durationMs } == b.frames.map { it.durationMs })
        assertTrue(item.load(small) === a)
    }

    /** Text and clocks draw natively on 13x13: two-line clock digits fill the rows, not a blur. */
    @Test fun clockDigitsAreCrisp() {
        val f = Effects.clock(small, 12, 34)
        assertTrue(f.pixels.all { it == 0 || it == 255 })
        val rows = (0 until small.size).filter { y -> (0 until small.size).any { x -> f.pixels[y * small.size + x] > 0 } }
        assertTrue("clock uses rows $rows", rows.size == 2 * BigDigits.GLYPH_HEIGHT)
    }

    /**
     * Contact sheets of every catalog entry's fullest 13x13 frame beside its Phone (3) frame, with names, written
     * only with -Pscreens=<folder> to `<screens.out>/phone4apro/`.
     */
    @Test fun sheet() {
        val out = System.getProperty("screens.out")?.let { File(it, "phone4apro") }
        assumeTrue(out != null)
        out!!.mkdirs()
        out.listFiles()?.forEach { it.delete() }
        val bigByName = ContentCatalog.entries(big).associateBy { it.name }
        val entries = ContentCatalog.entries(small)
        val cols = 8
        val tile = 190
        for ((k, chunk) in entries.chunked(64).withIndex()) {
            val img = BufferedImage(cols * tile, ((chunk.size + cols - 1) / cols) * (tile / 2 + 16), BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.color = Color(18, 18, 18); g.fillRect(0, 0, img.width, img.height)
            chunk.forEachIndexed { i, e ->
                val x0 = (i % cols) * tile
                val y0 = (i / cols) * (tile / 2 + 16)
                fun draw(p: DeviceProfile, shots: List<ContentCatalog.Shot>, ox: Int, cell: Int) {
                    val px = shots.maxByOrNull { s -> s.pixels.sum() }?.pixels ?: return
                    for (c in 0 until p.cellCount) {
                        if (!p.mask[c]) continue
                        val v = px[c].coerceIn(0, 255).coerceAtLeast(28)
                        g.color = Color(v, v, v)
                        g.fillRect(ox + (c % p.size) * cell, y0 + 4 + (c / p.size) * cell, cell - 1, cell - 1)
                    }
                }
                draw(small, e.render(), x0 + 4, 6)
                bigByName[e.name]?.let { draw(big, it.render(), x0 + 92, 3) }
                g.color = Color(200, 120, 90)
                g.drawString(e.name.takeLast(30), x0 + 4, y0 + tile / 2 + 10)
            }
            g.dispose()
            ImageIO.write(img, "png", File(out, "catalog-%03d.png".format(k + 1)))
        }
    }
}
