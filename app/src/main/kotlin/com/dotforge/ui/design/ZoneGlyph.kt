package com.dotforge.ui.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.dotforge.device.GlyphStroke
import com.dotforge.device.Pt
import com.dotforge.device.ZoneLayout
import java.util.concurrent.ConcurrentHashMap

/** Nothing's recording-light red, for the lights that are red on the phone. */
val GlyphRed = Color(0xFFFF3B30)

/**
 * Drawing a phone's Glyph lights ([ZoneLayout]) in a box: where the layout sits in it, and its strokes as point lists,
 * worked out once per layout.
 */
object ZoneGlyph {
    /** Where layout units land in a [w] x [h] box: x' = ox + x * scale. */
    data class Fit(val scale: Float, val ox: Float, val oy: Float) {
        fun toBox(p: Pt) = Offset(ox + p.x * scale, oy + p.y * scale)
        fun toLayout(o: Offset) = Pt((o.x - ox) / scale, (o.y - oy) / scale)
    }

    /** [layout] centred in the box with [pad] (a fraction) around it. Bars are kept narrow so six squares don't fill a tile. */
    fun fit(layout: ZoneLayout, w: Float, h: Float, pad: Float = 0.08f): Fit {
        val room = 1f - 2 * pad
        val heightShare = if (layout.bands) 0.78f else room
        val s = minOf(w * room / layout.width, h * heightShare / layout.height)
        return Fit(s, (w - layout.width * s) / 2f, (h - layout.height * s) / 2f)
    }

    private val shapes = ConcurrentHashMap<String, List<List<List<Pt>>>>()

    /** Per light, per stroke, the points to draw (a dot is one point). */
    fun shapes(layout: ZoneLayout): List<List<List<Pt>>> = shapes.getOrPut(layout.id) {
        layout.zones.map { z -> z.strokes.map { it.points(layout.strokeWidth / 3f) } }
    }

    /** True when light [ch] of [layout] is a round dot rather than a strip. */
    fun isDot(layout: ZoneLayout, ch: Int): Boolean = layout.zones[ch].strokes.all { it is GlyphStroke.Dot }
}

/**
 * The phone's Glyph lights, each lit by its value in [values] (0-255, one per light; null for all off): off lights in
 * [off], lit ones white (red for the recording light) with a soft glow. [minStroke] keeps lights visible in small
 * tiles. [highlight] outlines one light (the editor's last touch).
 */
fun DrawScope.drawZones(layout: ZoneLayout, values: IntArray?, off: Color, minStroke: Float, highlight: Int = -1) {
    val fit = ZoneGlyph.fit(layout, size.width, size.height)
    val shapes = ZoneGlyph.shapes(layout)
    val width = maxOf(layout.strokeWidth * fit.scale, minStroke)
    val cap = if (layout.bands) StrokeCap.Butt else StrokeCap.Round
    for ((ch, strokes) in shapes.withIndex()) {
        val v = values?.getOrNull(ch)?.coerceIn(0, 255) ?: 0
        val base = if (layout.zones[ch].red) GlyphRed else Color.White
        val color = if (v == 0) off else base.copy(alpha = 0.3f + 0.7f * v / 255f)
        for (pts in strokes) {
            if (pts.size == 1) {
                val c = fit.toBox(pts[0])
                if (v > 0) drawCircle(base.copy(alpha = 0.14f * v / 255f), width * 1.3f, c)
                drawCircle(color, width * 0.62f, c)
                if (ch == highlight) drawCircle(Color.White.copy(alpha = 0.7f), width * 0.9f, c, style = Stroke(width * 0.18f))
                continue
            }
            val path = Path().apply {
                val first = fit.toBox(pts[0])
                moveTo(first.x, first.y)
                for (i in 1 until pts.size) { val o = fit.toBox(pts[i]); lineTo(o.x, o.y) }
            }
            if (ch == highlight) drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(width * 1.9f, cap = cap, join = StrokeJoin.Round))
            else if (v > 0) drawPath(path, base.copy(alpha = 0.14f * v / 255f), style = Stroke(width * 2.4f, cap = cap, join = StrokeJoin.Round))
            drawPath(path, color, style = Stroke(width, cap = cap, join = StrokeJoin.Round))
        }
    }
}
