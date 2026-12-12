package com.dotforge.device.library

import com.dotforge.device.DeviceProfile
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pixel-art-aware shrinking of the 25x25 library sprites to a smaller matrix (the Phone (4a) Pro's 13x13).
 *
 * The generic [com.dotforge.device.Resample] averages, which turns pixel art into grey smudges. Here:
 * - one lit bounding box is taken across every frame of the sprite, so the animation keeps its place and doesn't jitter;
 * - art drawn in 2x2 / 3x3 / 4x4 blocks is first reduced to its own pixels, and art that then fits is copied dot for
 *   dot (or at a whole-number scale), with no resampling at all;
 * - otherwise the largest scale whose picture stays inside the round mask is used (at most 1.5 % of the lit dots, and
 *   5 % of any one frame, may fall outside it);
 * - each new dot takes the brightness level that covers most of it, when lit pixels cover at least half of it: levels
 *   stay the sprite's own, never an average of two;
 * - a sprite that moves keeps moving: if its frames would all come out the same, the next smaller size is tried;
 * - then thin details are kept: a pixel brighter than both neighbours on a row or a column (a 1-dot outline, a spark,
 *   an eye highlight) lights the dot its centre falls in, and a pixel darker than all four neighbours (a pupil, a
 *   button hole) darkens its dot unless a bright detail claimed it.
 *
 * Sprites that still don't read at 13x13 are listed in [HIDDEN_ON_COMPACT] and left out of the library on compact grids.
 */
internal object SpriteShrink {
    /** Most of a sprite's lit dots, over all frames, that may fall outside the round mask. */
    const val MAX_CLIP = 0.015
    /** Most of one frame's lit dots that may fall outside the round mask. */
    const val MAX_CLIP_FRAME = 0.05
    /** Exact (unresampled) placements smaller than this many dots across are passed over for a larger shrink. */
    const val MIN_EXACT = 9
    private const val MIN_SIZE = 5

    /** The placement found for a sprite: its frames on the target grid (masked) and how they were made. */
    class Fit(
        val frames: List<IntArray>,
        /** Target dots per source pixel, along the larger side of the sprite's box. */
        val scale: Double,
        /** True when no resampling happened: dot-for-dot or a whole-number scale of the sprite's own pixels. */
        val exact: Boolean,
        /** Share of all lit dots that fell outside the mask and were dropped. */
        val clipped: Double,
        /** The sprite's box on the source grid (x, y, width, height) and its size on the target grid. */
        val box: IntArray, val width: Int, val height: Int, val ox: Int, val oy: Int,
    )

    /** [frames] (full [from] grids) on [to]'s grid; [to] must be smaller than [from]. */
    fun shrink(frames: List<IntArray>, from: DeviceProfile, to: DeviceProfile): List<IntArray> = fit(frames, from.size, to).frames

    fun fit(frames: List<IntArray>, n: Int, to: DeviceProfile): Fit {
        val box = litBox(frames, n) ?: return Fit(frames.map { IntArray(to.cellCount) }, 1.0, true, 0.0, intArrayOf(0, 0, 0, 0), 0, 0, 0, 0)
        val t = to.size
        // A sprite that moves must still move: a placement whose frames all come out the same is passed over for the
        // next smaller one (a 1-dot wiggle can need another phase), and used only if no size keeps the motion.
        val moves = frames.map { it.toList() }.toSet().size > 1
        var first: Fit? = null
        fun take(f: Fit?): Fit? {
            if (f == null) return null
            if (first == null) first = f
            return if (!moves || f.frames.map { it.toList() }.toSet().size > 1) f else null
        }
        // Art drawn in blocks: try it at its own pixels, dot for dot or at a whole-number scale.
        val block = blockSize(frames, n, box)
        if (block != null) {
            val (b, bx, by) = block
            val m = (n - minOf(bx, by) + b - 1) / b
            val native = frames.map { f -> IntArray(m * m) { c -> at(f, n, bx + (c % m) * b, by + (c / m) * b) } }
            val nb = litBox(native, m)!!
            val side = max(nb[2], nb[3])
            for (j in 3 downTo 1) {
                if (side * j > t || side * j < MIN_EXACT) continue
                take(place(native, m, nb, nb[2] * j, nb[3] * j, to)?.copyAs(scale = j.toDouble() / b, exact = true, box = box))?.let { return it }
            }
        }
        val side = max(box[2], box[3])
        if (side <= t && side >= MIN_EXACT) take(place(frames, n, box, box[2], box[3], to)?.copyAs(exact = true))?.let { return it }
        for (s in minOf(t, side - 1) downTo MIN_SIZE) {
            val k = s.toDouble() / side
            val tw = max(1, (box[2] * k).roundToInt()); val th = max(1, (box[3] * k).roundToInt())
            take(place(frames, n, box, tw, th, to))?.let { return it }
        }
        // Real sprites always fit by 5 dots across; keep something on screen regardless.
        return first ?: place(frames, n, box, MIN_SIZE, MIN_SIZE, to, force = true)!!
    }

    private fun Fit.copyAs(scale: Double = this.scale, exact: Boolean = this.exact, box: IntArray = this.box) =
        Fit(frames, scale, exact, clipped, box, width, height, ox, oy)

    /** The sprite drawn [tw] x [th] dots at the offset (of the two nearest the centre) that clips least; null if it clips too much. */
    private fun place(frames: List<IntArray>, n: Int, box: IntArray, tw: Int, th: Int, to: DeviceProfile, force: Boolean = false): Fit? {
        val t = to.size
        var best: Fit? = null
        var bestWorst = 0.0
        for (oy in setOf((t - th) / 2, (t - th + 1) / 2)) for (ox in setOf((t - tw) / 2, (t - tw + 1) / 2)) {
            val raw = frames.map { render(it, n, box, tw, th, ox, oy, t) }
            var lit = 0; var out = 0; var worst = 0.0
            for (f in raw) {
                var fl = 0; var fo = 0
                for (c in f.indices) if (f[c] > 0) { fl++; if (!to.mask[c]) fo++ }
                lit += fl; out += fo
                if (fl > 0) worst = max(worst, fo.toDouble() / fl)
            }
            val clip = if (lit == 0) 0.0 else out.toDouble() / lit
            val b = best
            if (b == null || clip < b.clipped || (clip == b.clipped && worst < bestWorst)) {
                best = Fit(raw.map { f -> IntArray(f.size) { if (to.mask[it]) f[it] else 0 } }, tw.toDouble() / box[2], false, clip, box, tw, th, ox, oy)
                bestWorst = worst
            }
        }
        val b = best!!
        return if (force || (b.clipped <= MAX_CLIP && bestWorst <= MAX_CLIP_FRAME)) b else null
    }

    /** One source frame drawn [tw] x [th] dots at ([ox], [oy]) on a [t] x [t] canvas (not yet masked). */
    private fun render(f: IntArray, n: Int, box: IntArray, tw: Int, th: Int, ox: Int, oy: Int, t: Int): IntArray {
        val (x0, y0, w, h) = box
        val kx = tw.toDouble() / w; val ky = th.toDouble() / h
        val wx = spans(x0, w, tw); val wy = spans(y0, h, th)
        val out = IntArray(t * t)
        val area = HashMap<Int, Double>()
        for (ty in 0 until th) for (tx in 0 until tw) {
            area.clear()
            var total = 0.0; var lit = 0.0
            for ((sy, ay) in wy[ty]) for ((sx, ax) in wx[tx]) {
                val a = ax * ay; val v = at(f, n, sx, sy)
                total += a
                if (v > 0) { lit += a; area[v] = (area[v] ?: 0.0) + a }
            }
            if (lit * 2 >= total && area.isNotEmpty()) {
                // the level covering most of the dot; a tie goes to the brighter one
                out[(oy + ty) * t + ox + tx] = area.entries.maxWith(compareBy<Map.Entry<Int, Double>> { it.value }.thenBy { it.key }).key
            }
        }
        // thin details: every source pixel belongs to the dot its centre falls in
        val bright = HashMap<Int, Int>(); val dark = HashMap<Int, Int>()
        for (sy in y0 until y0 + h) for (sx in x0 until x0 + w) {
            val cell = (oy + floor((sy + 0.5 - y0) * ky).toInt()) * t + ox + floor((sx + 0.5 - x0) * kx).toInt()
            val v = at(f, n, sx, sy)
            val l = at(f, n, sx - 1, sy); val r = at(f, n, sx + 1, sy); val u = at(f, n, sx, sy - 1); val d = at(f, n, sx, sy + 1)
            if ((v > l && v > r) || (v > u && v > d)) { if (v > (bright[cell] ?: 0)) bright[cell] = v }
            else if (v < l && v < r && v < u && v < d) { if (v < (dark[cell] ?: Int.MAX_VALUE)) dark[cell] = v }
        }
        for ((cell, v) in bright) if (out[cell] < v) out[cell] = v
        for ((cell, v) in dark) if (cell !in bright && out[cell] > v) out[cell] = v
        return out
    }

    /** For each of [tw] target cells, the source cells under it (from [x0], [w] wide) with their overlap. */
    private fun spans(x0: Int, w: Int, tw: Int): List<List<Pair<Int, Double>>> {
        val step = w.toDouble() / tw
        return List(tw) { t ->
            val a = x0 + t * step; val b = x0 + (t + 1) * step
            val list = ArrayList<Pair<Int, Double>>(3)
            var s = floor(a).toInt()
            while (s < b - 1e-9) {
                val ov = minOf(b, s + 1.0) - max(a, s.toDouble())
                if (ov > 1e-9) list += s to ov
                s++
            }
            list
        }
    }

    private fun at(f: IntArray, n: Int, x: Int, y: Int): Int = if (x in 0 until n && y in 0 until n) f[y * n + x] else 0

    /** x, y, width, height of the cells lit in any frame, or null when nothing is lit. */
    internal fun litBox(frames: List<IntArray>, n: Int): IntArray? {
        var x0 = n; var y0 = n; var x1 = -1; var y1 = -1
        for (f in frames) for (c in f.indices) if (f[c] > 0) {
            val x = c % n; val y = c / n
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /**
     * The block size (4, 3 or 2) and grid origin when every frame is made of solid b x b blocks (the sprite was drawn
     * at a smaller size and scaled up), or null.
     */
    private fun blockSize(frames: List<IntArray>, n: Int, box: IntArray): Triple<Int, Int, Int>? {
        val (x0, y0, w, h) = box
        for (b in intArrayOf(4, 3, 2)) for (dy in 0 until b) for (dx in 0 until b) {
            val bx = x0 - dx; val by = y0 - dy
            val ok = frames.all { f ->
                var y = by
                var good = true
                while (good && y < y0 + h) {
                    var x = bx
                    while (good && x < x0 + w) {
                        val v = at(f, n, x, y)
                        for (yy in y until y + b) for (xx in x until x + b) if (at(f, n, xx, yy) != v) good = false
                        x += b
                    }
                    y += b
                }
                good
            }
            if (ok) return Triple(b, bx, by)
        }
        return null
    }

    /** True when sprite [id] is listed in the library on [p]: everywhere but compact grids, where [HIDDEN_ON_COMPACT] leaves some out. */
    fun shownOn(id: String, p: DeviceProfile): Boolean = !p.isCompact || id !in HIDDEN_ON_COMPACT

    private const val BANNER = "scrolling banner: its letters shrink below reading size (the Text designs draw words natively)"
    private const val PAINTING = "painting: shading and brush detail turn to noise at 13x13"
    private const val SCENE = "busy story scene: figures and props merge"

    /**
     * Sprites left out of the library on compact grids, each with why. Found by the checks in SpriteShrinkTest
     * (scrolling banners, blank frames, motion lost) and a review of every sprite's 13x13 picture beside its Phone (3)
     * one (SpriteShrinkTest writes that sheet with -Pscreens=<folder>). A saved design or alert that names one still
     * loads, shrunk the same way.
     */
    val HIDDEN_ON_COMPACT: Map<String, String> = linkedMapOf(
        // scrolling banners
        "sprite-happy-new-year" to BANNER, "sprite-happy-birthday" to BANNER, "sprite-merry-christmas" to BANNER,
        "sprite-happy-diwali" to BANNER, "sprite-eid-mubarak" to BANNER, "sprite-happy-halloween" to BANNER,
        "sprite-happy-easter" to BANNER, "sprite-happy-holi" to BANNER, "sprite-happy-hanukkah" to BANNER,
        "sprite-happy-lunar-new-year" to BANNER, "sprite-love-you" to BANNER, "sprite-good-morning" to BANNER,
        "sprite-good-night" to BANNER, "sprite-welcome" to BANNER, "sprite-congrats" to BANNER, "sprite-thank-you" to BANNER,
        "sprite-game-on" to BANNER, "sprite-on-air" to BANNER, "sprite-open" to BANNER,
        // lettering and digits inside a picture
        "sprite-level-up" to "its lettering breaks up", "sprite-new-year-2027" to "the digits 2027 become unreadable",
        // fine patterns and particles
        "sprite-rangoli" to "the pattern's 1-dot rings scramble", "sprite-chakri" to "the spinning sparks turn to scattered dots",
        "sprite-diya-row" to "each lamp shrinks to a dot or two", "sprite-sky-lantern" to "the lanterns shrink to single dots",
        "sprite-spooky-eyes" to "the pairs of eyes lose their shape", "sprite-health-hearts" to "the hearts merge into one bar",
        // paintings
        "sprite-art-mona-lisa" to PAINTING, "sprite-art-starry-night" to PAINTING, "sprite-art-the-scream" to PAINTING,
        "sprite-art-great-wave" to PAINTING, "sprite-art-girl-pearl-earring" to PAINTING, "sprite-art-sunflowers" to PAINTING,
        "sprite-art-creation-of-adam" to PAINTING, "sprite-art-water-lilies" to PAINTING, "sprite-art-birth-of-venus" to PAINTING,
        "sprite-art-wanderer-sea-of-fog" to PAINTING,
        // story scenes
        "sprite-legend-headless-horseman" to SCENE, "sprite-legend-loch-ness" to SCENE, "sprite-legend-medusa" to SCENE,
        "sprite-legend-trojan-horse" to SCENE, "sprite-alice-rabbit-hole" to SCENE, "sprite-white-rabbit-late" to SCENE,
        "sprite-mad-hatter-tea" to SCENE, "sprite-gingerbread-man-run" to SCENE, "sprite-dorothy-silver-shoes" to SCENE,
        "sprite-scarecrow-of-oz" to SCENE, "sprite-tin-woodman-oil" to SCENE, "sprite-three-pigs-huff-puff" to SCENE,
        "sprite-tortoise-and-hare" to SCENE, "sprite-jack-beanstalk" to SCENE, "sprite-sherlock-holmes-clue" to SCENE,
        "sprite-robin-hood-split-arrow" to SCENE, "sprite-santa-chimney" to SCENE,
    )
}
