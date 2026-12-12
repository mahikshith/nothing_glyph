package com.dotforge.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dotforge.AppGraph
import com.dotforge.device.DeviceProfile
import com.dotforge.device.DeviceProfiles
import com.dotforge.device.Frame
import com.dotforge.phone.PhoneDetection
import com.dotforge.phone.PhoneSettings
import com.dotforge.ui.design.Chevron
import com.dotforge.ui.design.ChoiceRows
import com.dotforge.ui.design.FullSheet
import com.dotforge.ui.design.GlyphPreview
import com.dotforge.ui.design.Hint
import com.dotforge.ui.design.ListRow
import com.dotforge.ui.design.RowDivider
import com.dotforge.ui.design.RowGroup
import com.dotforge.ui.design.SectionLabel

/**
 * A still picture of [p]'s matrix: every other LED lit, so the dot size and count show even at 40 dp (a Phone (3)'s
 * fine grain beside a (4a) Pro's larger dots).
 */
fun matrixFrame(p: DeviceProfile): Frame =
    Frame(p, IntArray(p.cellCount) { i -> if (p.mask[i] && (i % p.size + i / p.size) % 2 == 0) 220 else 0 })

/** The matrix phones as choice rows: a small picture of each matrix, its name, "25×25 matrix", a check on [selected]. */
@Composable
fun PhoneChoices(
    selected: DeviceProfile,
    modifier: Modifier = Modifier,
    title: (DeviceProfile) -> String = { it.name },
    onPick: (DeviceProfile) -> Unit,
) = ChoiceRows(
    options = DeviceProfiles.all,
    selected = selected,
    title = title,
    subtitle = { PhoneDetection.matrix(it) },
    modifier = modifier,
    preview = { p -> GlyphPreview(remember(p) { matrixFrame(p) }, p.name) },
    onPick = onPick,
)

/**
 * Profile's Phone section: which phone this is ("Nothing Phone (4a) Pro · 13×13 matrix"), and "Preview as another
 * phone". On a phone DotForge detected, the Phone row only shows; on any other it opens the pick ([onPick]).
 */
@Composable
fun PhoneSection(onPick: () -> Unit, onPreview: () -> Unit) {
    val own = AppGraph.profile
    val preview by AppGraph.previewProfile.collectAsStateWithLifecycle()
    val detected = PhoneSettings.resolution.detected
    SectionLabel("Phone")
    RowGroup {
        if (detected) ListRow("Phone", subtitle = PhoneDetection.describe(own))
        else ListRow("Phone", subtitle = PhoneDetection.describe(own), trailing = { Chevron() }, onClick = onPick)
        RowDivider()
        ListRow(
            "Preview as another phone", subtitle = if (preview.id == own.id) "Off" else preview.name,
            trailing = { Chevron() }, onClick = onPreview,
        )
    }
}

/**
 * The pick on a phone DotForge can't name. Choosing another phone turns Done into Restart: the matrix is fixed for
 * the process, so DotForge opens again on the new one.
 */
@Composable
fun PhonePickerSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val current = AppGraph.profile
    var picked by rememberSaveable { mutableStateOf(current.id) }
    val choice = DeviceProfiles.byId(picked) ?: current
    val changed = choice.id != current.id
    FullSheet(
        onDismiss, "Which phone?", subtitle = "DotForge can't tell on this phone.",
        confirm = if (changed) "Restart" else "Done",
        onConfirm = {
            if (PhoneSettings.pick(ctx, choice, current)) PhoneSettings.restart(ctx) else onDismiss()
        },
    ) {
        PhoneChoices(choice, onPick = { picked = it.id })
        if (changed) Hint("DotForge restarts to switch.")
    }
}

/** "Preview as another phone": only the on-screen previews change; the Glyph keeps this phone's matrix. */
@Composable
fun PreviewPhoneSheet(onDismiss: () -> Unit) {
    val own = AppGraph.profile
    val preview by AppGraph.previewProfile.collectAsStateWithLifecycle()
    FullSheet(onDismiss, "Preview as", subtitle = "Changes previews on screen only.") {
        PhoneChoices(
            preview,
            title = { if (it.id == own.id) "${it.name} (this phone)" else it.name },
            onPick = { AppGraph.setPreviewProfile(it) },
        )
    }
}
