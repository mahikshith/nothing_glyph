package com.dotforge.ui.home

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dotforge.AppGraph
import com.dotforge.device.Animation
import com.dotforge.device.library.AnimationLibrary
import com.dotforge.device.library.Categories
import com.dotforge.device.library.LibraryItem
import com.dotforge.toys.AlwaysOn
import com.dotforge.toys.HubFace
import com.dotforge.toys.LIBRARY_PREFIX
import com.dotforge.ui.design.DotMatrix
import com.dotforge.ui.design.LocalReduceMotion
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.rememberPreviewProfile
import com.dotforge.ui.design.rememberSnacks
import com.dotforge.ui.library.LibraryActions
import kotlinx.coroutines.delay

/**
 * Presets: finished designs that go on the Glyph in one tap. A tap shows it on the Glyph now and makes it what
 * Always-on shows, with Undo; press and hold opens it (Edit a copy, Use for…). Two rows of four, no carousel.
 */
object Presets {
    val items: List<LibraryItem> get() = AnimationLibrary.items(Categories.Presets)

    /** The preset Always-on shows now, if it shows one alone. */
    fun current(): String? {
        val ids = AppGraph.toys.galleryIds
        if (AppGraph.toys.hubFace != HubFace.GALLERY || ids.size != 1) return null
        return ids.first().takeIf { it.startsWith(LIBRARY_PREFIX + "set-") }?.removePrefix(LIBRARY_PREFIX)
    }

    /** Puts [item] on the Glyph now and on Always-on; returns how to put back what was there. */
    fun apply(item: LibraryItem): () -> Unit {
        val face = AppGraph.toys.hubFace
        val gallery = AppGraph.toys.galleryIds
        AppGraph.toys.galleryIds = setOf(LIBRARY_PREFIX + item.id)
        AppGraph.toys.hubFace = HubFace.GALLERY
        LibraryActions.tryOn(item)
        return {
            AppGraph.toys.galleryIds = gallery
            AppGraph.toys.hubFace = face
            AppGraph.arbiter.remove(LibraryActions.TRY_ID)
        }
    }
}

/** Emil Kowalski's ease-out (quint): quick to respond, soft to settle. */
private val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private const val PRESS_MS = 160
private const val SELECT_MS = 180

@Composable
internal fun PresetsSection(alwaysOnOurs: Boolean?, onChanged: () -> Unit, onOpen: (String) -> Unit) {
    val items = remember { Presets.items }
    if (items.isEmpty()) return
    val ctx = LocalContext.current
    val snacks = rememberSnacks()
    var current by remember { mutableStateOf(Presets.current()) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Presets", Modifier.fillMaxWidth().padding(top = Tokens.Gap + Tokens.Tiny).semantics { heading() },
            style = MaterialTheme.typography.labelMedium, color = Tokens.Secondary,
        )
        Text(
            "Tap one to put it on your Glyph. Press and hold to change it.",
            Modifier.fillMaxWidth().padding(bottom = Tokens.Small),
            style = MaterialTheme.typography.bodySmall, color = Tokens.Secondary,
        )
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = Tokens.Small), horizontalArrangement = Arrangement.spacedBy(Tokens.Small)) {
                row.forEach { item ->
                    PresetTile(item, selected = current == item.id, Modifier.weight(1f), onOpen = { onOpen(item.id) }) {
                        val before = current
                        val undo = Presets.apply(item)
                        current = item.id
                        onChanged()
                        val message = if (alwaysOnOurs == false) "${item.name} is on. Set DotForge as Always-on to keep it." else "${item.name} is on your Glyph"
                        val setUp = if (alwaysOnOurs == false) AlwaysOn.setUpIntent(ctx) else null
                        if (setUp != null) snacks?.show(message, "Set up") { open(ctx, setUp) }
                        else snacks?.show(message) { undo(); current = before; onChanged() }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun open(ctx: Context, intent: android.content.Intent) {
    runCatching { ctx.startActivity(intent) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetTile(item: LibraryItem, selected: Boolean, modifier: Modifier, onOpen: () -> Unit, onApply: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val p = rememberPreviewProfile()
    val poster = remember(item.id, p) { AnimationLibrary.thumbnail(item, p) }
    val anim = remember(item.id, p) { item.load(p) }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    // a press is felt at once (scale 0.97); nothing else moves on a screen people open many times a day
    val scale by animateFloatAsState(if (pressed && !reduce) 0.97f else 1f, if (reduce) snap<Float>() else tween<Float>(PRESS_MS, easing = EaseOut), label = "press")
    val ring by animateColorAsState(if (selected) Color.White else Color.Transparent, if (reduce) snap<Color>() else tween<Color>(SELECT_MS, easing = EaseOut), label = "ring")
    // only the preset that is on plays, so Home stays calm; with Remove animations it stays still
    var frame by remember(item.id, p) { mutableStateOf(poster) }
    LaunchedEffect(item.id, p, selected, reduce) {
        if (!selected || reduce || anim.frames.size < 2) { frame = poster; return@LaunchedEffect }
        while (true) for (f in anim.frames) {
            frame = f.frame
            delay(f.durationMs.coerceAtLeast(Animation.MIN_FRAME_MS).toLong())
        }
    }
    val large = LocalDensity.current.fontScale >= 1.3f
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .combinedClickable(
                interactionSource = press, indication = null, role = Role.Button,
                onClickLabel = "Put on Glyph", onLongClickLabel = "Change it", onLongClick = onOpen, onClick = onApply,
            )
            .semantics(mergeDescendants = true) { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DotMatrix(
            frame.pixels, p,
            Modifier.fillMaxWidth().aspectRatio(1f).border(1.5.dp, ring, RoundedCornerShape(50)).padding(Tokens.Tiny),
        )
        Text(
            item.name, Modifier.padding(top = Tokens.Tiny), style = MaterialTheme.typography.labelMedium,
            color = if (selected) Tokens.Text else Tokens.Secondary, textAlign = TextAlign.Center,
            maxLines = if (large) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
