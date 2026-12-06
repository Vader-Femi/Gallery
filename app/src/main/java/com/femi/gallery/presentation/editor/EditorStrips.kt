package com.femi.gallery.presentation.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.edit.ColorMatrices
import com.femi.gallery.domain.edit.EditFilter
import com.femi.gallery.domain.edit.EditState
import com.femi.gallery.presentation.common.springyPress
import com.femi.gallery.presentation.viewer.ViewerIconButton
import kotlin.math.roundToInt

/*
 * The controls of the editor's tools. Each tool gets a slim strip (one to three short rows) that opens above the row of
 * tools, instead of a tall panel, so the photo keeps the room. Haptics come from LocalHapticFeedback (the gate).
 * The full expressive restyle of these sliders and chips is patch 5c-2.
 */

/** The strip of [tool]: crop shapes and turns, one adjustment at a time, filters, or markup. */
@Composable
internal fun ToolStrip(tool: EditorTool, state: EditorUiState, viewModel: EditorViewModel) {
    when (tool) {
        EditorTool.Crop -> CropStrip(state, viewModel)
        EditorTool.Adjust -> AdjustStrip(state.edit, viewModel)
        EditorTool.Filters -> FiltersStrip(state, viewModel)
        EditorTool.Markup -> MarkupPanel(state, viewModel)
    }
}

/** Turns and flips, then the shapes the crop box can be locked to, all in one row that scrolls sideways. */
@Composable
private fun CropStrip(state: EditorUiState, viewModel: EditorViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewerIconButton(
            icon = Icons.AutoMirrored.Outlined.RotateLeft,
            contentDescription = stringResource(R.string.editor_rotate_left),
            onClick = { viewModel.rotate(clockwise = false) },
            width = 40.dp,
            height = 40.dp,
            iconSize = 22.dp,
        )
        ViewerIconButton(
            icon = Icons.AutoMirrored.Outlined.RotateRight,
            contentDescription = stringResource(R.string.editor_rotate_right),
            onClick = { viewModel.rotate(clockwise = true) },
            width = 40.dp,
            height = 40.dp,
            iconSize = 22.dp,
        )
        ViewerIconButton(
            icon = Icons.Outlined.Flip,
            contentDescription = stringResource(R.string.editor_flip),
            onClick = viewModel::flipHorizontal,
            width = 40.dp,
            height = 40.dp,
            iconSize = 22.dp,
        )
        CropAspect.entries.forEach { aspect ->
            FilterChip(
                selected = state.aspect == aspect,
                onClick = { viewModel.selectAspect(aspect) },
                label = { Text(stringResource(aspect.label)) },
            )
        }
    }
}

/** What the Adjust strip can change; the sliders that were stacked in a tall panel become one chip each. */
private enum class AdjustKind(@StringRes val label: Int, val range: ClosedFloatingPointRange<Float>) {
    Brightness(R.string.adjust_brightness, -1f..1f),
    Contrast(R.string.adjust_contrast, -1f..1f),
    Saturation(R.string.adjust_saturation, -1f..1f),
    Warmth(R.string.adjust_warmth, -1f..1f),
    Straighten(R.string.adjust_straighten, -45f..45f),
    Sharpen(R.string.adjust_sharpen, 0f..1f),
    Vignette(R.string.adjust_vignette, 0f..1f);

    fun value(edit: EditState): Float = when (this) {
        Brightness -> edit.brightness
        Contrast -> edit.contrast
        Saturation -> edit.saturation
        Warmth -> edit.warmth
        Straighten -> edit.straightenAngle
        Sharpen -> edit.sharpen
        Vignette -> edit.vignette
    }

    fun change(viewModel: EditorViewModel, value: Float) = when (this) {
        Brightness -> viewModel.setBrightness(value)
        Contrast -> viewModel.setContrast(value)
        Saturation -> viewModel.setSaturation(value)
        Warmth -> viewModel.setWarmth(value)
        Straighten -> viewModel.setStraighten(value)
        Sharpen -> viewModel.setSharpen(value)
        Vignette -> viewModel.setVignette(value)
    }
}

/** A row of adjustments to choose from, and one slider for the chosen one. */
@Composable
private fun AdjustStrip(edit: EditState, viewModel: EditorViewModel) {
    var chosen by rememberSaveable { mutableStateOf(AdjustKind.Brightness) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(AdjustKind.entries) { kind ->
                FilterChip(
                    selected = chosen == kind,
                    onClick = { chosen = kind },
                    label = { Text(stringResource(kind.label)) },
                )
            }
        }
        val value = chosen.value(edit)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = value.coerceIn(chosen.range.start, chosen.range.endInclusive),
                onValueChange = { chosen.change(viewModel, it) },
                onValueChangeFinished = viewModel::commitChange,
                valueRange = chosen.range,
                modifier = Modifier.weight(1f),
            )
            Text(
                // Straighten is in degrees, the others in percent.
                text = (value * if (chosen.range.endInclusive > 2f) 1f else 100f).roundToInt().toString(),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.width(40.dp).padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun FiltersStrip(state: EditorUiState, viewModel: EditorViewModel) {
    val bitmap = state.cropped ?: state.oriented
    val thumbnail: ImageBitmap? = remember(bitmap) { bitmap?.asImageBitmap() }
    val feedback = LocalHapticFeedback.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(EditFilter.entries) { filter ->
            val selected = state.edit.filter == filter
            Column(
                modifier = Modifier.clickable {
                    feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    viewModel.setFilter(filter)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(
                            width = if (selected) 2.dp else 0.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(12.dp),
                        ),
                ) {
                    if (thumbnail != null) {
                        Image(
                            bitmap = thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(ColorMatrices.filter(filter))),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Text(
                    text = stringResource(filterLabel(filter)),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@StringRes
private fun filterLabel(filter: EditFilter): Int = when (filter) {
    EditFilter.None -> R.string.filter_none
    EditFilter.Vivid -> R.string.filter_vivid
    EditFilter.Warm -> R.string.filter_warm
    EditFilter.Cool -> R.string.filter_cool
    EditFilter.Mono -> R.string.filter_mono
    EditFilter.Noir -> R.string.filter_noir
    EditFilter.Sepia -> R.string.filter_sepia
    EditFilter.Fade -> R.string.filter_fade
    EditFilter.Dramatic -> R.string.filter_dramatic
}

/** The one row of tools at the bottom; it scrolls sideways when there are more than fit. Choosing the open tool closes it. */
@Composable
internal fun ToolRow(selected: EditorTool?, onSelect: (EditorTool?) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        ToolButton(Icons.Outlined.Crop, R.string.editor_tool_crop, selected == EditorTool.Crop) {
            onSelect(if (selected == EditorTool.Crop) null else EditorTool.Crop)
        }
        ToolButton(Icons.Outlined.Tune, R.string.editor_tool_adjust, selected == EditorTool.Adjust) {
            onSelect(if (selected == EditorTool.Adjust) null else EditorTool.Adjust)
        }
        ToolButton(Icons.Outlined.PhotoFilter, R.string.editor_tool_filters, selected == EditorTool.Filters) {
            onSelect(if (selected == EditorTool.Filters) null else EditorTool.Filters)
        }
        ToolButton(Icons.Outlined.Brush, R.string.editor_tool_markup, selected == EditorTool.Markup) {
            onSelect(if (selected == EditorTool.Markup) null else EditorTool.Markup)
        }
    }
}

/** A tool: an icon and its name in a tonal pill that is filled when the tool is open, with the spring press and a click. */
@Composable
private fun ToolButton(icon: ImageVector, @StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    val feedback = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.springyPress(interaction),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null)
            Text(text = stringResource(label), style = MaterialTheme.typography.labelMedium)
        }
    }
}
