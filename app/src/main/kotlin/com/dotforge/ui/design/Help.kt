package com.dotforge.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Progressive disclosure: screens keep one short line at most, and anything that needs explaining (priority, what
 * blocking does, why a permission is asked) sits behind this small info button, which opens an [EdgeSheet] of
 * [HelpPoint]s. [description] is what TalkBack reads, like "About timers"; keep it unique on a screen.
 */
@Composable
fun InfoButton(description: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Outlined.Info, contentDescription = description, tint = Tokens.Secondary, modifier = Modifier.size(20.dp))
    }

/** A numbered point of a help sheet: its number in a small circle, a one-line heading, and one short sentence. */
@Composable
fun HelpPoint(number: Int, title: String, text: String?) {
    Row(Modifier.fillMaxWidth().padding(top = Tokens.Gutter), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).background(Tokens.Raised, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$number", style = MaterialTheme.typography.labelLarge) }
        Column(Modifier.weight(1f).padding(start = Tokens.Gap)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = Tokens.Secondary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
