package com.dotforge.device.library

import com.dotforge.device.DeviceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The library's sprites on the Phone (4a) Pro: shrunk as pixel art ([SpriteShrink]), never smeared, and the ones that
 * don't read at 13x13 ([SpriteShrink.HIDDEN_ON_COMPACT]) left out of its listings. With -Pscreens=<folder> it also
 * writes `sprites-4apro.txt`: every sprite's scores and its 13x13 picture beside its Phone (3) one, for review.
 */
class SpriteShrinkTest {
    private val small = DeviceProfile.Phone4aPro
    private val big = DeviceProfile.Phone3

    private class Pair2(val e: SpriteStore.Entry, val big: List<IntArray>, val small: List<IntArray>)

    private val sprites: List<Pair2> by lazy {
        SpriteStore.entries.map { e ->
            Pair2(e, SpriteStore.load(e, big).frames.map { it.frame.pixels }, SpriteStore.load(e, small).frames.map { it.frame.pixels })
        }
    }

    private fun lit(f: IntArray) = f.any { it > 0 }

    /** Every sprite listed on the 4a Pro lights nothing outside the mask and never goes blank where Phone (3) shows something. */
    @Test fun everySpriteShownOnTheFourAProStaysInsideTheMaskAndNeverGoesBlank() {
        val problems = ArrayList<String>()
        for (s in sprites.filter { SpriteShrink.shownOn(it.e.id, small) }) {
            assertEquals(s.e.id, s.big.size, s.small.size)
            s.small.forEachIndexed { i, f ->
                assertEquals(small.cellCount, f.size)
                val outside = f.indices.count { f[it] != 0 && !small.mask[it] }
                if (outside > 0) problems += "${s.e.id} frame $i lights $outside dots outside the mask"
                // a frame that is dark on Phone (3) too (a blink, a check mark before it draws) may stay dark
                if (!lit(f) && lit(s.big[i])) problems += "${s.e.id} frame $i is blank"
            }
            if (s.small.none(::lit)) problems += "${s.e.id} lights nothing"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Through the library too: what a 4a Pro tile and its player show. */
    @Test fun libraryItemsOnTheFourAProUseTheShrinkAndStayInsideTheMask() {
        for (item in AnimationLibrary.all.filter { it.kind == ItemKind.SPRITE && it.availableOn(small) }) {
            val a = item.load(small)
            assertTrue(item.id, a.profile === small)
            for ((i, f) in a.frames.withIndex()) for (c in 0 until small.cellCount) {
                if (!small.mask[c]) assertEquals("${item.id} frame $i cell $c", 0, f.frame.pixels[c])
            }
            assertTrue(item.id, AnimationLibrary.thumbnail(item, small).pixels.any { it > 0 })
            assertEquals(item.id, item.load(big).frames.map { it.durationMs }, a.frames.map { it.durationMs })
        }
    }

    /** No averaged greys: every lit dot on the 4a Pro carries one of the sprite's own brightness levels. */
    @Test fun brightnessLevelsStayTheSpritesOwn() {
        for (s in sprites) {
            val levels = s.big.flatMap { f -> f.filter { it > 0 } }.toSet()
            val used = s.small.flatMap { f -> f.filter { it > 0 } }.toSet()
            assertTrue("${s.e.id} uses ${used - levels}", levels.containsAll(used))
        }
    }

    /** Art drawn in 2x2 blocks on Phone (3) is halved back to its own pixels, dot for dot: nothing is resampled. */
    @Test fun blockArtIsNotResampled() {
        for (id in listOf("sprite-cupcake", "sprite-jelly-pebble", "sprite-dreidel")) {
            val s = sprites.first { it.e.id == id }
            assertTrue(id, SpriteShrink.fit(s.big, big.size, small).exact)
            s.big.indices.forEach { i -> assertEquals(id, s.big[i].count { it > 0 }, 4 * s.small[i].count { it > 0 }) }
        }
    }

    /** One box for all frames: a sprite that stands still on Phone (3) stands still on the 4a Pro (no jitter). */
    @Test fun stillPartsDoNotJitter() {
        for (s in sprites) {
            val bigBoxes = s.big.mapNotNull { SpriteShrink.litBox(listOf(it), big.size)?.toList() }.toSet()
            if (bigBoxes.size != 1 || s.big.size < 2) continue
            val smallBoxes = s.small.mapNotNull { SpriteShrink.litBox(listOf(it), small.size)?.toList() }.toSet()
            assertTrue("${s.e.id}: $smallBoxes", smallBoxes.size == 1)
        }
    }

    /**
     * The automatic checks: a sprite that fails one (a scrolling banner, a frame gone blank, its motion lost) is hidden on
     * the 4a Pro; every hidden id is a real sprite.
     */
    @Test fun spritesFailingTheChecksAreHidden() {
        val ids = SpriteStore.entries.map { it.id }.toSet()
        for (id in SpriteShrink.HIDDEN_ON_COMPACT.keys) assertTrue("unknown sprite $id", id in ids)
        val failing = sprites.filter { failure(it) != null }.map { it.e.id }
        val shown = failing.filter { it !in SpriteShrink.HIDDEN_ON_COMPACT }
        assertTrue("fail the checks but are shown: " + shown.joinToString { "$it (${failure(sprites.first { s -> s.e.id == it })})" }, shown.isEmpty())
    }

    private fun failure(s: Pair2): String? = when {
        s.e.sourceFrames == 0 -> "scrolling banner"
        s.small.indices.any { !lit(s.small[it]) && lit(s.big[it]) } -> "blank frame"
        moves(s.big) && s.small.map { it.toList() }.toSet().size == 1 -> "motion lost"
        else -> null
    }

    /** True when some two frames differ in 3 dots or more (a 1-dot glint, like the sword's tip, doesn't count as motion). */
    private fun moves(frames: List<IntArray>): Boolean {
        val first = frames.first()
        return frames.any { f -> f.indices.count { f[it] != first[it] } >= 3 }
    }

    /** The listing helpers leave hidden sprites out on the 4a Pro only; they still load by id. */
    @Test fun hiddenSpritesAreLeftOutOfCompactListingsOnly() {
        val hidden = "sprite-art-mona-lisa"
        val item = AnimationLibrary.item(hidden)!!
        assertFalse(item.availableOn(small))
        assertTrue(item.availableOn(big))
        assertTrue(AnimationLibrary.itemsOn(item.category, big).contains(item))
        assertFalse(AnimationLibrary.itemsOn(item.category, small).contains(item))
        assertEquals(AnimationLibrary.items(item.category), AnimationLibrary.itemsOn(item.category, big))
        assertTrue(AnimationLibrary.searchOn("mona lisa", big).contains(item))
        assertFalse(AnimationLibrary.searchOn("mona lisa", small).contains(item))
        assertTrue(item.load(small).frames.isNotEmpty())
        for (c in AnimationLibrary.categories - Categories.Lights) assertTrue(c.title, AnimationLibrary.itemsOn(c, small).isNotEmpty())
        // only sprites are ever left out (and the light patterns, which are for phones with Glyph lights)
        assertTrue(AnimationLibrary.all.filter { !it.availableOn(small) && it.category != Categories.Lights }.all { it.kind == ItemKind.SPRITE })
    }

    /** Scores and 13x13 pictures of every sprite, written only with -Pscreens=<folder>. */
    @Test fun report() {
        val dir = System.getProperty("screens.out") ?: return
        val out = StringBuilder()
        val shown = sprites.count { SpriteShrink.shownOn(it.e.id, small) }
        out.append("Sprites on the Phone (4a) Pro: ${sprites.size}, shown $shown, hidden ${sprites.size - shown}\n")
        out.append("scale = target dots per source pixel; iou = lit shape kept (source pixels vs the dot each falls in); motion = distinct frames 25x25 -> 13x13\n\n")
        for (s in sprites) {
            val fit = SpriteShrink.fit(s.big, big.size, small)
            val verdict = SpriteShrink.HIDDEN_ON_COMPACT[s.e.id]?.let { "HIDDEN: $it" } ?: "shown"
            val motion = "${s.big.map { it.toList() }.toSet().size}->${s.small.map { it.toList() }.toSet().size}"
            out.append("%s  scale %.2f%s  clip %.1f%%  iou %.2f  motion %s  %s\n".format(
                s.e.id, fit.scale, if (fit.exact) " exact" else "", fit.clipped * 100, iou(s, fit), motion, verdict))
            val i = s.big.indices.maxByOrNull { s.big[it].sum() } ?: 0
            val b = fit.box
            val left = (b[1] until b[1] + b[3]).map { y -> (b[0] until b[0] + b[2]).joinToString("") { x -> ch(s.big[i][y * big.size + x]) } }
            val right = (0 until small.size).map { y -> (0 until small.size).joinToString("") { x -> if (small.mask[y * small.size + x]) ch(s.small[i][y * small.size + x]) else " " } }
            for (r in 0 until maxOf(left.size, right.size)) {
                out.append("   ").append((left.getOrNull(r) ?: "").padEnd(b[2])).append("    ").append(right.getOrNull(r) ?: "").append('\n')
            }
            out.append('\n')
        }
        File(dir).mkdirs()
        File(dir, "sprites-4apro.txt").writeText(out.toString())
    }

    private fun ch(v: Int) = if (v == 0) "·" else " .:-=+*#%@"[minOf(9, 1 + v * 9 / 256)].toString()

    private fun iou(s: Pair2, fit: SpriteShrink.Fit): Double {
        val (x0, y0, w, h) = fit.box
        if (w == 0) return 1.0
        val kx = fit.width.toDouble() / w; val ky = fit.height.toDouble() / h
        val scores = s.big.indices.filter { lit(s.big[it]) }.map { i ->
            var inter = 0; var union = 0
            for (y in y0 until y0 + h) for (x in x0 until x0 + w) {
                val a = s.big[i][y * big.size + x] > 0
                val tx = fit.ox + ((x + 0.5 - x0) * kx).toInt(); val ty = fit.oy + ((y + 0.5 - y0) * ky).toInt()
                val bb = s.small[i][ty * small.size + tx] > 0
                if (a && bb) inter++
                if (a || bb) union++
            }
            if (union == 0) 1.0 else inter.toDouble() / union
        }
        return if (scores.isEmpty()) 1.0 else scores.average()
    }
}
