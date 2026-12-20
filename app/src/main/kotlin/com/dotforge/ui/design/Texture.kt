package com.dotforge.ui.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString

/**
 * Nothing's dot-grid paper: a faint square grid of dots behind a panel, [pitch] apart, at [alpha] white, fading out
 * towards the edges so the panel reads as lit from its middle. Drawn once per size; it never moves, so it costs nothing
 * while previews play.
 */
fun Modifier.dotGrid(pitch: Dp = 10.dp, alpha: Float = 0.07f, fade: Boolean = true): Modifier = drawBehind {
    val step = pitch.toPx()
    val r = 0.9.dp.toPx()
    val cx = size.width / 2
    val cy = size.height / 2
    val reach = maxOf(cx, cy) * 1.15f
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) {
            val d = if (fade) (kotlin.math.hypot(x - cx, y - cy) / reach).coerceIn(0f, 1f) else 0f
            val a = alpha * (1f - d * d)
            if (a > 0.004f) drawCircle(Color.White.copy(alpha = a), r, Offset(x, y))
            x += step
        }
        y += step
    }
}

/** A soft white glow from the middle of a panel, as if the Glyph behind it were on: [strength] 0-1. */
fun Modifier.glyphGlow(strength: Float): Modifier = drawBehind {
    if (strength <= 0f) return@drawBehind
    drawCircle(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.10f * strength.coerceIn(0f, 1f)),
            1f to Color.Transparent,
            center = Offset(size.width / 2, size.height / 2), radius = size.minDimension * 0.62f,
        ),
        radius = size.minDimension * 0.62f,
    )
}

/**
 * For a label drawn in Nothing's mono capitals: TalkBack and tests read [label] as written ("Quick switches"), not
 * letter by letter in capitals, and it stays a heading.
 */
fun Modifier.capsLabel(label: String): Modifier = clearAndSetSemantics {
    text = AnnotatedString(label)
    heading()
}
