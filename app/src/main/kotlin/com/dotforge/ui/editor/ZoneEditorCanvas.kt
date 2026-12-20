package com.dotforge.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dotforge.device.FrameOp
import com.dotforge.device.LayerKind
import com.dotforge.device.ZoneLayout
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.ZoneGlyph
import com.dotforge.ui.design.drawZones

/**
 * The editor on a phone with Glyph lights (Phone (1), (2), (2a), (3a), (4a), (4b)): the phone's own lights where they
 * sit on the back. A tap or drag over a light sets the whole light to the brush shade (Erase turns it off; Brighten
 * and Dim step it), so every frame is a set of light levels. The frame itself is still the canvas frame the rest of
 * the app plays, with each light's cells painted ([ZoneLayout.paint]), so it reads back exactly on the phone.
 */
@Composable
fun ZoneEditorCanvas(s: EditorSession, zones: ZoneLayout, side: Dp, modifier: Modifier = Modifier) {
    val p = s.doc.profile
    @Suppress("UNUSED_EXPRESSION") s.tick
    val pixels = s.visible()
    val lights = zones.project(pixels, p)
    var touched by remember { mutableIntStateOf(-1) }
    val label = buildString {
        append("Glyph light editor")
        if (s.doc.size > 1) append(", frame ${s.doc.cur + 1} of ${s.doc.size}")
        append(", ${lights.count { it > 0 }} of ${zones.channelCount} lights on")
    }
    Canvas(
        modifier.size(side)
            .semantics {
                contentDescription = label
                customActions = listOf(
                    CustomAccessibilityAction("Clear frame") { s.edit { clearFrame() }; true },
                    CustomAccessibilityAction("All lights on") { s.edit { draw { f -> for (ch in 0 until zones.channelCount) zones.paint(f.pixels, p, ch, s.brush.value) } }; true },
                    CustomAccessibilityAction("Invert") { s.edit { change(FrameOp.INVERT, all = false) }; true },
                    CustomAccessibilityAction("Next frame") { s.step(true); true },
                    CustomAccessibilityAction(if (s.playing) "Pause" else "Play") { s.togglePlay(); true },
                )
            }
            .pointerInput(s, zones) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (s.playing) { s.pause(); down.consume(); return@awaitEachGesture }
                    if (s.layer != LayerKind.DRAWING) { down.consume(); return@awaitEachGesture }
                    fun light(o: Offset): Int {
                        val fit = ZoneGlyph.fit(zones, size.width.toFloat(), size.height.toFloat())
                        val at = fit.toLayout(o)
                        // reach a finger's width past the light, so thin strips are easy to hit
                        return zones.hit(at.x, at.y, zones.strokeWidth + 14.dp.toPx() / fit.scale)
                    }
                    s.doc.beginStroke()
                    val done = HashSet<Int>()
                    // a gesture that starts on a light already at the brush shade turns lights off, so a tap toggles
                    var clearing: Boolean? = null
                    fun set(ch: Int) {
                        if (ch < 0 || !done.add(ch)) return
                        touched = ch
                        val cells = zones.regions(p)[ch]
                        val now = cells.maxOfOrNull { s.doc.current[it] } ?: 0
                        val v = when {
                            s.tool == Tool.ERASE -> 0
                            s.brush.mode == com.dotforge.device.BrushMode.BRIGHTEN -> (now + 64).coerceAtMost(255).coerceAtLeast(64)
                            s.brush.mode == com.dotforge.device.BrushMode.DIM -> (now - 64).coerceAtLeast(0)
                            (clearing ?: (now == s.brush.value).also { clearing = it }) -> 0
                            else -> s.brush.value
                        }
                        s.doc.draw { f -> zones.paint(f.pixels, p, ch, v) }
                        s.edit { }
                    }
                    set(light(down.position))
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.pressed } ?: break
                        set(light(c.position))
                        c.consume()
                    }
                    s.edit { endStroke() }
                }
            },
    ) {
        drawZones(zones, lights, Tokens.DotOff, minStroke = 3.dp.toPx(), highlight = touched)
    }
}
