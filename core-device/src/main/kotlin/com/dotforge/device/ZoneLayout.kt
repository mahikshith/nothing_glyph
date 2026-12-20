package com.dotforge.device

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One piece of a glyph's outline on the back of the phone, in its [ZoneLayout]'s own units (x right, y down).
 * Angles are in degrees, 0 pointing right and 90 pointing down, so -90 is straight up.
 */
sealed interface GlyphStroke {
    /** Points along the stroke, about [step] units apart, in drawing order. */
    fun points(step: Float = 1f): List<Pt>

    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : GlyphStroke {
        override fun points(step: Float): List<Pt> {
            val len = sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1))
            val n = max(1, (len / step).roundToInt())
            return List(n + 1) { i -> Pt(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n) }
        }
    }

    data class Arc(val cx: Float, val cy: Float, val r: Float, val fromDeg: Float, val toDeg: Float) : GlyphStroke {
        override fun points(step: Float): List<Pt> {
            val len = Math.toRadians(kotlin.math.abs(toDeg - fromDeg).toDouble()) * r
            val n = max(1, (len / step).roundToInt())
            return List(n + 1) { i ->
                val a = Math.toRadians((fromDeg + (toDeg - fromDeg) * i / n).toDouble())
                Pt(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
            }
        }
    }

    /** A round light with no length (the Phone (1) and (2) red dot). */
    data class Dot(val x: Float, val y: Float) : GlyphStroke {
        override fun points(step: Float) = listOf(Pt(x, y))
    }
}

data class Pt(val x: Float, val y: Float)

/** One SDK channel: the light that index of the brightness array drives. */
class GlyphZone(
    /** Nothing's own name for it ("C1_4", "A2"). */
    val name: String,
    val strokes: List<GlyphStroke>,
    /** The light is red (the recording light). */
    val red: Boolean = false,
)

/**
 * The Glyph lights of a phone without a matrix: one entry per SDK channel, in SDK order, with where each light sits
 * on the back. Every one of these phones draws on the same virtual 25×25 canvas as Phone (3), so designs, the
 * library and every feature work unchanged; [project] turns such a frame into one brightness per channel.
 *
 * How canvas cells reach channels ([regions], fixed per layout and disjoint, so a zone painted with [paint] reads
 * back exactly):
 * - the outer ring of the canvas, clockwise from 12 o'clock, is shared out along [progress] in order, so a ring that
 *   fills like a progress bar fills the phone's progress strip;
 * - each inner cell goes to the nearest light once the whole layout is scaled into the canvas, so a shape lights the
 *   lights it covers; bar phones ([bands]) share the inner rows out top to bottom instead, so a shape that rises
 *   climbs the bar.
 * A frame that lights only cells no channel owns lights every channel at the mean brightness of its lit cells, so an
 * alert never stays dark.
 *
 * Positions come from the Glyph Developer Kit's channel tables and published drawings of each phone; they are
 * measured, not Nothing's own drawings, and only matter for previews and for which cells feed which light.
 */
class ZoneLayout(
    val id: String,
    val width: Float,
    val height: Float,
    /** Width of a light in the drawing, in layout units. */
    val strokeWidth: Float,
    val zones: List<GlyphZone>,
    /** Channel indices in the order a progress value fills them. */
    val progress: List<Int>,
    /** Bar phones: square lights drawn with square ends, inner canvas rows shared out by height. */
    val bands: Boolean = false,
) {
    val channelCount: Int get() = zones.size

    private val regionCache = HashMap<String, Array<IntArray>>()

    /** For each channel, the cells of [canvas] whose brightness it shows. Disjoint; every channel owns at least one. */
    fun regions(canvas: DeviceProfile): Array<IntArray> = synchronized(regionCache) {
        regionCache.getOrPut("${canvas.size}:${canvas.radiusSquared}") { buildRegions(canvas) }
    }

    /** Channel that owns each cell of [canvas] (-1 for none). */
    fun owners(canvas: DeviceProfile): IntArray {
        val out = IntArray(canvas.cellCount) { -1 }
        regions(canvas).forEachIndexed { ch, cells -> for (c in cells) out[c] = ch }
        return out
    }

    /**
     * One brightness (0-255) per channel for a [canvas] frame: each light shows its brightest cell. Lit cells no light
     * owns (a picture in the middle) light every light: at their mean brightness when nothing else is lit, else at
     * [SHARE] of it under the lights' own values when they outnumber the owned lit cells, so a picture reads as the
     * whole Glyph pulsing with its own parts brighter.
     */
    fun project(frame: IntArray, canvas: DeviceProfile): IntArray {
        val regions = regions(canvas)
        val owners = ownerCache(canvas)
        val out = IntArray(channelCount)
        var ownedLit = 0
        for (ch in regions.indices) {
            var m = 0
            for (c in regions[ch]) { val v = frame.getOrElse(c) { 0 }; if (v > 0) ownedLit++; if (v > m) m = v }
            out[ch] = m.coerceIn(0, 255)
        }
        var sum = 0L
        var n = 0
        for (c in frame.indices) { val v = frame[c]; if (v > 0 && owners.getOrElse(c) { -1 } < 0) { sum += v.coerceAtMost(255); n++ } }
        if (n == 0) return out
        val mean = (sum / n).toInt()
        if (ownedLit == 0) out.fill(mean)
        else if (n > ownedLit) { val floor = (mean * SHARE).toInt(); for (ch in out.indices) if (out[ch] < floor) out[ch] = floor }
        return out
    }

    private val ownerMaps = HashMap<String, IntArray>()
    private fun ownerCache(canvas: DeviceProfile): IntArray = synchronized(ownerMaps) {
        ownerMaps.getOrPut("${canvas.size}:${canvas.radiusSquared}") { owners(canvas) }
    }

    /** [frame] with every cell of [channel] set to [value] (the zone editor, zone presets, glyph ringtones). */
    fun paint(frame: IntArray, canvas: DeviceProfile, channel: Int, value: Int) {
        for (c in regions(canvas)[channel]) frame[c] = value
    }

    /** A [canvas] frame that shows exactly [values] (one 0-255 value per channel). */
    fun frameOf(values: IntArray, canvas: DeviceProfile): IntArray {
        val f = IntArray(canvas.cellCount)
        for (ch in 0 until minOf(values.size, channelCount)) paint(f, canvas, ch, values[ch].coerceIn(0, 255))
        return f
    }

    /** Channel whose light is nearest the layout point ([x], [y]), within [reach] units; -1 for none. */
    fun hit(x: Float, y: Float, reach: Float = strokeWidth * 2.5f): Int {
        var best = -1
        var bestD = reach * reach
        zones.forEachIndexed { ch, z ->
            for (s in z.strokes) for (p in s.points(strokeWidth / 2)) {
                val d = (p.x - x) * (p.x - x) + (p.y - y) * (p.y - y)
                if (d < bestD) { bestD = d; best = ch }
            }
        }
        return best
    }

    private fun buildRegions(canvas: DeviceProfile): Array<IntArray> {
        val size = canvas.size
        val c = (size - 1) / 2f
        val owner = IntArray(canvas.cellCount) { -1 }
        // the outer ring, clockwise from the top, shared out along the progress strip
        val ring = canvas.ring
        for ((i, cell) in ring.withIndex()) owner[cell] = progress[i * progress.size / ring.size]
        val ringSet = ring.toHashSet()
        val inner = canvas.ledCells.filter { it !in ringSet }
        if (bands) {
            val ys = inner.map { it / size }
            val top = ys.min()
            val rows = ys.max() - top + 1
            for (cell in inner) owner[cell] = ((cell / size - top) * channelCount / rows).coerceIn(0, channelCount - 1)
        } else {
            val reach = sqrt(canvas.radiusSquared.toFloat()) - 1.2f
            val s = 2 * reach / max(width, height)
            val pts = zones.map { z -> z.strokes.flatMap { it.points(0.5f / s) }.map { Pt(c + (it.x - width / 2) * s, c + (it.y - height / 2) * s) } }
            for (cell in inner) {
                val x = (cell % size).toFloat()
                val y = (cell / size).toFloat()
                var best = -1
                var bestD = 0.9f * 0.9f
                for (ch in pts.indices) for (p in pts[ch]) {
                    val d = (p.x - x) * (p.x - x) + (p.y - y) * (p.y - y)
                    if (d < bestD) { bestD = d; best = ch }
                }
                if (best >= 0) owner[cell] = best
            }
            // a light no cell came near (a dot, or a short strip squeezed by the scale) takes the nearest free cell
            for (ch in zones.indices) {
                if (owner.any { it == ch }) continue
                val mid = pts[ch][pts[ch].size / 2]
                val free = inner.filter { owner[it] == -1 }.ifEmpty { inner }
                val cell = free.minBy { val dx = it % size - mid.x; val dy = it / size - mid.y; dx * dx + dy * dy }
                owner[cell] = ch
            }
        }
        return Array(channelCount) { ch -> (0 until canvas.cellCount).filter { owner[it] == ch }.toIntArray() }
    }

    companion object {
        /** How bright every light goes, as a share of their mean, under a picture drawn where no light sits. */
        const val SHARE = 0.6f

        private fun line(x1: Number, y1: Number, x2: Number, y2: Number) = GlyphStroke.Line(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat())
        private fun arc(cx: Number, cy: Number, r: Number, from: Number, to: Number) =
            GlyphStroke.Arc(cx.toFloat(), cy.toFloat(), r.toFloat(), from.toFloat(), to.toFloat())

        /** [count] zones named [prefix]1..n along an arc, the first at [from]. */
        private fun arcRun(prefix: String, count: Int, cx: Number, cy: Number, r: Number, from: Float, to: Float, gap: Float = 0.12f) =
            List(count) { i ->
                val step = (to - from) / count
                GlyphZone("$prefix${i + 1}", listOf(arc(cx, cy, r, from + step * (i + gap / 2), from + step * (i + 1 - gap / 2))))
            }

        /** [count] zones named [prefix]1..n along a straight line, the first at ([x1], [y1]). */
        private fun lineRun(prefix: String, count: Int, x1: Float, y1: Float, x2: Float, y2: Float, gap: Float = 0.15f) =
            List(count) { i ->
                val a = (i + gap / 2) / count
                val b = (i + 1 - gap / 2) / count
                GlyphZone("$prefix${i + 1}", listOf(line(x1 + (x2 - x1) * a, y1 + (y2 - y1) * a, x1 + (x2 - x1) * b, y1 + (y2 - y1) * b)))
            }

        /**
         * Phone (1): camera surround A1, diagonal B1, the round C1-C4, red dot E1 and the 8-part D1 strip under it
         * (D1_1 at the bottom). Indices: A1 0, B1 1, C1-C4 2-5, E1 6, D1_1-D1_8 7-14.
         */
        val Phone1 = ZoneLayout(
            "phone1", 182f, 382f, 6f,
            listOf(
                GlyphZone("A1", listOf(arc(32, 31, 19, 0, -180), line(13, 31, 13, 69), arc(32, 69, 19, 180, 0), line(51, 69, 51, 52))),
                GlyphZone("B1", listOf(line(155, 26, 124, 64))),
                GlyphZone("C1", listOf(arc(91, 210.5, 82.5, 168, 67))),
                GlyphZone("C2", listOf(arc(91, 210.5, 82.5, 67, 0), line(173.5, 210.5, 173.5, 191.5))),
                GlyphZone("C3", listOf(arc(91, 171.5, 82.5, -149, -27))),
                GlyphZone("C4", listOf(arc(91, 171.5, 82.5, -145, -180), line(8.5, 171.5, 8.5, 210.5), arc(91, 210.5, 82.5, 180, 168))),
                GlyphZone("E1", listOf(GlyphStroke.Dot(91f, 368f)), red = true),
            ) + lineRun("D1_", 8, 91f, 357f, 91f, 308f),
            progress = (7..14).toList(),
        )

        /**
         * Phone (2): camera surround A1 (top) and A2, diagonal B1, the 16-part C1 arc (C1_1 bottom right), C2-C6 round
         * the rest of the circle, red dot E1 and the 8-part D1 strip (D1_1 at the bottom).
         * Indices: A1 0, A2 1, B1 2, C1_1-C1_16 3-18, C2-C6 19-23, E1 24, D1_1-D1_8 25-32.
         */
        val Phone2 = ZoneLayout(
            "phone2", 182f, 389f, 6.3f,
            listOf(
                GlyphZone("A1", listOf(line(18, 60, 18, 36), arc(37.5, 36, 19.5, -180, 0), line(57, 36, 57, 46))),
                GlyphZone("A2", listOf(line(57, 59, 57, 78), arc(41, 78, 16, 0, 130))),
                GlyphZone("B1", listOf(line(155, 28, 124, 65))),
            ) + arcRun("C1_", 16, 91.7, 176, 80, -30f, -100f) + listOf(
                GlyphZone("C2", listOf(arc(91.7, 176, 80, -117, -154))),
                GlyphZone("C3", listOf(line(15, 150, 15, 197))),
                GlyphZone("C4", listOf(arc(91.7, 216, 80, 153, 76))),
                GlyphZone("C5", listOf(arc(91.7, 216, 80, 62, 27))),
                GlyphZone("C6", listOf(line(168.3, 195, 168.3, 233))),
                GlyphZone("E1", listOf(GlyphStroke.Dot(91.3f, 371f)), red = true),
            ) + lineRun("D1_", 8, 91.3f, 358f, 91.3f, 316f),
            progress = (3..18).toList(),
        )

        /**
         * Phone (2a) and (2a) Plus, round the camera: the 24-part C arc (C1 bottom left, C24 top right), the B bar on
         * the right and the short A arc bottom left. Indices: C1-C24 0-23, B 24, A 25.
         */
        val Phone2a = ZoneLayout(
            "phone2a", 314f, 283f, 11f,
            arcRun("C_", 24, 152.3, 144.2, 138.6, -164.2f, -115.3f) + listOf(
                GlyphZone("B", listOf(line(292.6, 91, 292.6, 187))),
                GlyphZone("A", listOf(arc(152.3, 144.2, 138.6, 153, 136))),
            ),
            progress = (0..23).toList(),
        )

        /**
         * Phone (3a) and (3a) Pro, three strips round the camera: C1-C20 top left (C1 bottom left), A1-A11 on the
         * right (A1 top), B1-B5 bottom left (B1 bottom right). Indices: C 0-19, A 20-30, B 31-35.
         */
        val Phone3a = ZoneLayout(
            "phone3a", 314f, 283f, 11f,
            arcRun("C_", 20, 150.2, 137.8, 136, -164f, -119.3f) +
                arcRun("A_", 11, 147, 140.2, 146.3, -14.6f, 31.2f) +
                lineRun("B_", 5, 56f, 239f, 30f, 204f),
            progress = (0..19).toList(),
        )

        private fun bar(id: String, count: Int) = ZoneLayout(
            id, 12f, count * 13.2f, 10f,
            List(count) { i -> GlyphZone("A_${i + 1}", listOf(line(6, 1.6 + i * 13.2, 6, 11.6 + i * 13.2)), red = i == count - 1) },
            // fills from the top down, so the ring's 12 o'clock feeds the top square and the red light comes last
            progress = (0 until count).toList(),
            bands = true,
        )

        /** Phone (4a): the Glyph Bar, six squares A1 (top) to A6 (bottom, red). */
        val Phone4a = bar("phone4a", 6)

        /** Phone (4b): the Glyph Bar, four squares A1 (top) to A4 (bottom, red). */
        val Phone4b = bar("phone4b", 4)
    }
}
