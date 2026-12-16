package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/**
 * The notebook being written in, shown by name; a tap opens every notebook as one list below it.
 * A row of chips that scrolls sideways stops working past a handful of notebooks on E Ink: the
 * names are cut off and the one in use slides out of view.
 */
@Composable
fun NotebookPicker(
    notebooks: List<Pair<String, String>>,
    activeId: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    label: String = "Defter",
) {
    var open by remember { mutableStateOf(false) }
    val active = notebooks.firstOrNull { it.first == activeId } ?: notebooks.firstOrNull()
    Box(modifier) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(max = 420.dp)
                .background(Paper)
                .border(if (open) 2.dp else 1.dp, Ink)
                .semantics { contentDescription = "$label: ${active?.second.orEmpty()}" }
                .clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                active?.second.orEmpty(),
                Modifier.weight(1f, fill = false),
                color = Ink,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(if (open) "⌃" else "⌄", color = Ink, fontSize = fontSize.sp)
        }
        if (open) {
            Popup(
                offset = IntOffset(0, 0),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .padding(top = 52.dp)
                        .widthIn(min = 280.dp, max = 460.dp)
                        .heightIn(max = 520.dp)
                        .background(Paper)
                        .border(1.5.dp, Ink)
                        .verticalScroll(rememberScrollState()),
                ) {
                    notebooks.forEachIndexed { index, (id, title) ->
                        val current = id == active?.first
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .then(if (index > 0) Modifier.topRule(1.dp) else Modifier)
                                .semantics { contentDescription = title; if (current) selected = true }
                                .clickable(role = Role.Button) {
                                    open = false
                                    onPick(id)
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                title,
                                color = Ink,
                                fontSize = (fontSize + 1).sp,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
