package com.femi.gallery.presentation.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.femi.gallery.R
import com.femi.gallery.domain.edit.MarkupMath
import com.femi.gallery.domain.edit.MarkupPalette
import com.femi.gallery.domain.edit.MarkupSticker
import com.femi.gallery.domain.edit.MarkupText
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveDialogButton

/** The text being typed: [id] is the text that is being changed, or null for a new one. */
private class TextEntry(val id: Long?, val initial: String)

/**
 * What the markup tool offers, as a slim strip above the tool row: a row of modes (pen, text, stickers) with Delete,
 * a row of colours (and the highlighter) or stickers, and a slider. Undo and Redo are in the top bar and cover the
 * markup like every other change.
 */
@Composable
fun MarkupPanel(state: EditorUiState, viewModel: EditorViewModel) {
    var entry by remember { mutableStateOf<TextEntry?>(null) }
    val selected = state.edit.markup.firstOrNull { it.id == state.selectedMarkupId }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip(R.string.markup_draw, state.markupMode == MarkupMode.Draw) { viewModel.setMarkupMode(MarkupMode.Draw) }
                ModeChip(R.string.markup_text, state.markupMode == MarkupMode.Text) { viewModel.setMarkupMode(MarkupMode.Text) }
                ModeChip(R.string.markup_stickers, state.markupMode == MarkupMode.Sticker) { viewModel.setMarkupMode(MarkupMode.Sticker) }
            }
            IconButton(onClick = viewModel::deleteSelected, enabled = selected != null) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.markup_delete))
            }
        }

        // Colours: for the pen, and for the selected text.
        if (state.markupMode != MarkupMode.Sticker) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MarkupPalette.colors.forEach { color ->
                    Swatch(color = color, chosen = color == state.penColor) { viewModel.setPenColor(color) }
                }
                if (state.markupMode == MarkupMode.Draw) {
                    FilterChip(
                        selected = state.highlighter,
                        onClick = { viewModel.setHighlighter(!state.highlighter) },
                        label = { Text(stringResource(R.string.markup_highlighter)) },
                        modifier = Modifier.padding(start = 8.dp).align(Alignment.CenterVertically),
                    )
                }
            }
        }

        when (state.markupMode) {
            MarkupMode.Draw -> {
                MarkupSlider(stringResource(R.string.markup_thickness), state.penWidth, 0.004f..0.04f, viewModel::setPenWidth)
            }

            MarkupMode.Text -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { entry = TextEntry(null, "") }) { Text(stringResource(R.string.markup_add_text)) }
                    if (selected is MarkupText) {
                        TextButton(onClick = { entry = TextEntry(selected.id, selected.text) }) {
                            Text(stringResource(R.string.markup_edit_text))
                        }
                    }
                }
                if (selected is MarkupText) {
                    MarkupSlider(
                        label = stringResource(R.string.markup_size),
                        value = selected.sizeFraction,
                        range = 0.03f..0.3f,
                        onChange = viewModel::setSelectedSize,
                        onChangeFinished = viewModel::commitChange,
                    )
                }
            }

            MarkupMode.Sticker -> {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    MarkupPalette.stickers.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clickable(role = Role.Button) { viewModel.addSticker(emoji) }
                                .semantics { contentDescription = emoji },
                            contentAlignment = Alignment.Center,
                        ) { Text(emoji, fontSize = 28.sp) }
                    }
                }
                if (selected is MarkupSticker) {
                    MarkupSlider(
                        label = stringResource(R.string.markup_size),
                        value = selected.sizeFraction,
                        range = 0.05f..0.6f,
                        onChange = viewModel::setSelectedSize,
                        onChangeFinished = viewModel::commitChange,
                    )
                }
            }
        }
    }

    entry?.let { current ->
        var text by remember(current) { mutableStateOf(current.initial) }
        ExpressiveAlertDialog(
            onDismissRequest = { entry = null },
            title = { Text(stringResource(R.string.markup_text)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.markup_text_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                ExpressiveDialogButton(
                    enabled = text.isNotBlank() || current.id != null,
                    onClick = {
                        if (current.id == null) viewModel.addText(text) else viewModel.editText(current.id, text)
                        entry = null
                    },
                ) { Text(stringResource(R.string.markup_done)) }
            },
            dismissButton = { ExpressiveDialogButton(onClick = { entry = null }) { Text(stringResource(R.string.picker_cancel)) } },
        )
    }
}

@Composable
private fun ModeChip(label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(stringResource(label)) })
}

/** A colour to pick: a 44 dp touch area around a 28 dp disc, with a ring when it is the one in use. */
@Composable
private fun Swatch(color: Int, chosen: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.markup_color)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(Color(color), CircleShape)
                .border(
                    BorderStroke(
                        if (chosen) 3.dp else 1.dp,
                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    CircleShape,
                ),
        )
    }
}

@Composable
private fun MarkupSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onChangeFinished: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(88.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Ask before cropping, turning or straightening removes the markup. */
@Composable
fun ConfirmClearMarkupDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    ExpressiveAlertDialog(
        destructive = true,
        icon = Icons.Outlined.Delete,
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.markup_clear_title)) },
        text = { Text(stringResource(R.string.markup_clear_body)) },
        confirmButton = { ExpressiveDialogButton(onClick = onConfirm) { Text(stringResource(R.string.markup_clear_confirm)) } },
        dismissButton = { ExpressiveDialogButton(onClick = onCancel) { Text(stringResource(R.string.editor_keep_editing)) } },
    )
}
