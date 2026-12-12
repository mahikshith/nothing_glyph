package com.dotforge.device.library

import com.dotforge.device.AlertEffects
import com.dotforge.device.DeviceProfile
import com.dotforge.device.GlyphLibrary
import com.dotforge.device.Resample
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Debug sheets: Phone (3) | resampled 13x13 | native 13x13, written only with -Pscreens=<folder>. */
class NativeSmallSheet {
    @Test fun sheet() {
        val out = System.getProperty("screens.out")?.let { File(it, "native13") }
        assumeTrue(out != null)
        out!!.mkdirs(); out.listFiles()?.forEach { it.delete() }
        val small = DeviceProfile.Phone4aPro; val big = DeviceProfile.Phone3
        val only = File(out.parentFile, "only.txt").takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }?.split(",")
        val items = (Generators.items + Originals.items).filter { only == null || only.any { o -> it.id.contains(o) } }
        val rowH = 100
        for ((k, chunk) in items.chunked(12).withIndex()) {
            val img = BufferedImage(1000, chunk.size * rowH, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.color = Color(18, 18, 18); g.fillRect(0, 0, img.width, img.height)
            chunk.forEachIndexed { r, item ->
                val y0 = r * rowH + 4
                fun draw(p: DeviceProfile, px: IntArray, ox: Int, cell: Int) {
                    for (c in 0 until p.cellCount) {
                        if (!p.mask[c]) continue
                        val v = px[c].coerceIn(0, 255).coerceAtLeast(30)
                        g.color = Color(v, v, v)
                        g.fillRect(ox + (c % p.size) * cell, y0 + (c / p.size) * cell, cell - 1, cell - 1)
                    }
                }
                val b = item.load(big).frames.map { it.frame.pixels }
                val bi = b.indices.maxByOrNull { b[it].sum() }!!
                draw(big, b[bi], 4, 3)
                val nat = try { item.load(small).frames.map { it.frame.pixels } } catch (t: Throwable) { println("FAIL ${item.id}: $t"); g.color = Color.RED; g.drawString("FAIL ${item.id} $t", 84, y0 + 40); return@forEachIndexed }
                val res = b.map { Resample.adapt(it, big, small) }
                fun picks(n: Int, full: Int) = listOf(full, n / 4, n / 2, 3 * n / 4).map { it.coerceIn(0, n - 1) }
                picks(res.size, bi).forEachIndexed { j, f -> draw(small, res[f], 84 + j * 92, 7) }
                val ni = nat.indices.maxByOrNull { nat[it].sum() }!!
                picks(nat.size, ni).forEachIndexed { j, f -> draw(small, nat[f], 84 + 4 * 92 + 12 + j * 92, 7) }
                g.color = Color(220, 140, 100)
                g.drawString(item.id.removePrefix("orig-"), 84 + 8 * 92 + 16, y0 + 40)
                g.drawString("${b.size}/${nat.size}f", 84 + 8 * 92 + 16, y0 + 58)
            }
            g.dispose()
            ImageIO.write(img, "png", File(out, "s%02d.png".format(k + 1)))
        }
        glyphSheet(out)
    }

    /** Built-in glyphs: Phone (3) | resampled | native, 8 to a row; then the reminder bell's frames. */
    private fun glyphSheet(out: File) {
        val small = DeviceProfile.Phone4aPro; val big = DeviceProfile.Phone3
        val glyphs = GlyphLibrary.all.filter { !it.animated }
        val perRow = 6; val cellW = 3 * 100 + 20
        val rows = (glyphs.size + perRow - 1) / perRow + 2
        val img = BufferedImage(perRow * cellW, rows * 110, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(18, 18, 18); g.fillRect(0, 0, img.width, img.height)
        fun draw(p: DeviceProfile, px: IntArray, ox: Int, oy: Int, cell: Int) {
            for (c in 0 until p.cellCount) {
                if (!p.mask[c]) continue
                val v = px[c].coerceIn(0, 255).coerceAtLeast(30)
                g.color = Color(v, v, v)
                g.fillRect(ox + (c % p.size) * cell, oy + (c / p.size) * cell, cell - 1, cell - 1)
            }
        }
        glyphs.forEachIndexed { i, gl ->
            val ox = (i % perRow) * cellW; val oy = (i / perRow) * 110 + 4
            val b = gl.still(big).pixels
            draw(big, b, ox + 4, oy, 3)
            draw(small, Resample.adapt(b, big, small), ox + 84, oy, 7)
            draw(small, gl.still(small).pixels, ox + 84 + 96, oy, 7)
            g.color = Color(220, 140, 100); g.drawString(gl.id, ox + 84 + 196, oy + 50)
        }
        val bell = AlertEffects.reminder(small).frames
        val oy = ((glyphs.size + perRow - 1) / perRow) * 110 + 4
        bell.forEachIndexed { j, f -> draw(small, f.frame.pixels, 4 + (j % 12) * 96, oy + (j / 12) * 105, 7) }
        g.dispose()
        ImageIO.write(img, "png", File(out, "glyphs.png"))
    }
}
