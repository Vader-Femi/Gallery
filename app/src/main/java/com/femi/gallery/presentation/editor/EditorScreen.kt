package com.femi.gallery.presentation.editor

import com.femi.gallery.presentation.common.GatedDropdownMenu
import kotlin.math.roundToInt
import com.femi.gallery.domain.edit.RegionMath
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.FlowPreview
import androidx.compose.runtime.snapshotFlow
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.femi.gallery.R
import com.femi.gallery.domain.edit.MarkupItem
import com.femi.gallery.domain.edit.MarkupMath
import com.femi.gallery.domain.edit.CropHitTest
import com.femi.gallery.domain.edit.TouchMode
import com.femi.gallery.domain.edit.ZoomMath
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveDialogButton
import com.femi.gallery.presentation.common.ExpressivePillButton
import com.femi.gallery.presentation.selection.WriteRequestHandler
import com.femi.gallery.presentation.viewer.ViewerIconButton
import com.femi.gallery.presentation.common.surfaceContainerBar
import com.femi.gallery.domain.edit.CropTouch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorScreen(
    onClose: () -> Unit,
    onReady: () -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val requestClose: () -> Unit = { if (state.edit.isUnchanged) onClose() else confirmDiscard = true }
    BackHandler(onBack = requestClose)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                EditorEvent.Saved -> {
                    Toast.makeText(context, R.string.toast_edit_saved, Toast.LENGTH_SHORT).show()
                    onClose()
                }
                EditorEvent.SaveFailed ->
                    Toast.makeText(context, R.string.toast_edit_failed, Toast.LENGTH_LONG).show()
                EditorEvent.Reverted ->
                    Toast.makeText(context, R.string.toast_reverted, Toast.LENGTH_SHORT).show()
                EditorEvent.RevertFailed ->
                    Toast.makeText(context, R.string.toast_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    WriteRequestHandler(batches = viewModel.batches, onSuccess = {})

    // Only changes to the colors need a new filter; crop drags happen far more often.
    val edit = state.edit
    val previewFilter = remember(edit.brightness, edit.contrast, edit.saturation, edit.warmth, edit.filter) {
        ColorFilter.colorMatrix(ColorMatrix(edit.colorMatrix()))
    }

    // Replacing overwrites the photo for good, so it is only done after the person has agreed to it.
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    if (confirmReplace) {
        ExpressiveAlertDialog(
            destructive = true,
            onDismissRequest = { confirmReplace = false },
            title = { Text(stringResource(R.string.editor_replace_title)) },
            text = { Text(stringResource(R.string.editor_replace_body)) },
            confirmButton = {
                ExpressiveDialogButton(onClick = {
                    confirmReplace = false
                    viewModel.saveReplacingOriginal()
                }) { Text(stringResource(R.string.editor_replace_confirm)) }
            },
            dismissButton = {
                Row {
                    ExpressiveDialogButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.picker_cancel)) }
                    ExpressiveDialogButton(onClick = {
                        confirmReplace = false
                        viewModel.saveAsCopy()
                    }) { Text(stringResource(R.string.editor_save_copy)) }
                }
            },
        )
    }

    // Putting the original back throws away the edits that are not saved, so it asks first.
    var confirmRevert by rememberSaveable { mutableStateOf(false) }
    if (confirmRevert) {
        ExpressiveAlertDialog(
            destructive = true,
            icon = Icons.Outlined.History,
            onDismissRequest = { confirmRevert = false },
            title = { Text(stringResource(R.string.editor_revert_title)) },
            text = { Text(stringResource(R.string.editor_revert_body)) },
            confirmButton = {
                ExpressiveDialogButton(onClick = {
                    confirmRevert = false
                    viewModel.revertToOriginal()
                }) { Text(stringResource(R.string.action_revert_original)) }
            },
            dismissButton = {
                ExpressiveDialogButton(onClick = { confirmRevert = false }) { Text(stringResource(R.string.picker_cancel)) }
            },
        )
    }

    val viewport = rememberEditorViewport()

    // The viewer stays up over the editor while it opens and fades away once the photo is on screen (see
    // ViewerSession.finishHandOverToEditor); the bars come in at the same moment, so the two cross-fade.
    var barsIn by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) {
        if (!state.loading) {
            barsIn = true
            onReady()
        }
    }
    val barsProgress by animateFloatAsState(
        targetValue = if (barsIn) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "editor bars",
    )

    // Bars on top and at the bottom are tonal and opaque, and own the system-bar insets; the photo gets all the rest.
    Surface(color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(modifier = Modifier.fillMaxSize()) {
            EditorTopBar(
                modifier = Modifier.graphicsLayer {
                    alpha = barsProgress
                    translationY = -(1f - barsProgress) * 24.dp.toPx()
                },
                canRevert = state.canRevert && !state.saving,
                onRevert = { confirmRevert = true },
                canUndo = state.canUndo && !state.saving,
                canRedo = state.canRedo && !state.saving,
                canSave = !state.loading && !state.saving && !edit.isUnchanged,
                canReset = !edit.isUnchanged && !state.saving,
                onClose = requestClose,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onReset = viewModel::reset,
                // A camera raw file is never written over: it is saved as a copy, with no question.
                onSaveReplace = { if (state.isRaw) viewModel.saveAsCopy() else confirmReplace = true },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                EditorCanvas(state = state, viewModel = viewModel, colorFilter = previewFilter, viewport = viewport)
                FitButton(viewport = viewport, hidden = state.tool == EditorTool.Crop, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp))
                if (state.saving) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                            // Takes the touches, so that nothing is edited while the photo is being saved.
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { LoadingIndicator() }
                }
            }

            EditorBottomBar(
                state = state,
                viewModel = viewModel,
                modifier = Modifier.graphicsLayer {
                    alpha = barsProgress
                    translationY = (1f - barsProgress) * 24.dp.toPx()
                },
            )
        }
    }

    if (state.confirmClearMarkup) {
        ConfirmClearMarkupDialog(onConfirm = viewModel::confirmClearingMarkup, onCancel = viewModel::cancelClearingMarkup)
    }

    if (confirmDiscard) {
        ExpressiveAlertDialog(
            destructive = true,
            icon = Icons.Outlined.Delete,
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_body)) },
            confirmButton = { ExpressiveDialogButton(onClick = onClose) { Text(stringResource(R.string.editor_discard_confirm)) } },
            dismissButton = {
                ExpressiveDialogButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.editor_keep_editing)) }
            },
        )
    }
}

/** Close, Undo, Redo and Save; Reset is in the menu. A tonal opaque bar like the viewer's. */
@Composable
private fun EditorTopBar(
    canRevert: Boolean,
    onRevert: () -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    canSave: Boolean,
    canReset: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    onSaveReplace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerBar) // opaque: the photo never shows through
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ViewerIconButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.editor_close),
            onClick = onClose,
        )
        Box(modifier = Modifier.weight(1f))
        ViewerIconButton(
            icon = Icons.AutoMirrored.Outlined.Undo,
            contentDescription = stringResource(R.string.markup_undo),
            onClick = onUndo,
            enabled = canUndo,
        )
        ViewerIconButton(
            icon = Icons.AutoMirrored.Outlined.Redo,
            contentDescription = stringResource(R.string.editor_redo),
            onClick = onRedo,
            enabled = canRedo,
        )
        Box {
            ViewerIconButton(
                icon = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.action_more),
                onClick = { menuOpen = true },
            )
            GatedDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_reset)) },
                    enabled = canReset,
                    onClick = {
                        menuOpen = false
                        onReset()
                    },
                    modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)),
                )
                // Only where there is an original to go back to, as in the viewer's menu.
                if (canRevert) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_revert_original)) },
                        leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRevert()
                        },
                        modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
        ExpressivePillButton(onClick = onSaveReplace, enabled = canSave) {
            Text(stringResource(R.string.editor_save), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The strip of the open tool above the one row of tools; with no tool open there is only the row. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorBottomBar(state: EditorUiState, viewModel: EditorViewModel, modifier: Modifier = Modifier) {
    // While the strip folds away the tool is already null, so what it showed is kept until it is gone.
    var lastTool by remember { mutableStateOf(EditorTool.Adjust) }
    SideEffect { state.tool?.let { lastTool = it } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerBar) // opaque, like the top bar
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        AnimatedVisibility(
            visible = state.tool != null,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        ) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                ToolStrip(tool = state.tool ?: lastTool, state = state, viewModel = viewModel)
            }
        }
        ToolRow(selected = state.tool, onSelect = viewModel::selectTool)
    }
}

/** Brings the photo back to fit; it is there only while the photo is zoomed in (and not in the crop tool). */
@Composable
private fun FitButton(viewport: EditorViewportState, hidden: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        // Not in the crop tool: there the box and the photo are always brought together after a gesture.
        visible = !hidden && ZoomMath.isZoomed(viewport.transform),
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        ViewerIconButton(
            icon = Icons.Outlined.FitScreen,
            contentDescription = stringResource(R.string.editor_fit),
            onClick = viewport::animateToFit,
        )
    }
}

/** The photo, filling its space, with the markup on it (zoomed with it) and the crop box over it (not scaled). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, FlowPreview::class)
@Composable
private fun EditorCanvas(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colorFilter: ColorFilter,
    viewport: EditorViewportState,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            state.loading -> LoadingIndicator()
            state.loadFailed -> Text(stringResource(R.string.editor_load_failed))
            else -> {
                val cropping = state.tool == EditorTool.Crop && !state.showOriginal
                val showingOriginal = state.showOriginal
                val bitmap = (
                    when {
                        showingOriginal -> state.original
                        cropping -> state.oriented
                        else -> state.effects ?: state.cropped
                    }
                    ) ?: return@Box
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                val cropTool = state.tool == EditorTool.Crop
                // In this order: the viewport must know about the crop tool before it places a photo of a new size.
                SideEffect { viewport.syncCrop(cropping, state.edit.crop) }
                SideEffect { viewport.setPhoto(bitmap.width, bitmap.height) }

                // Zoomed in, the 2048 px preview runs out of pixels: once the zoom has settled, the part of the photo on
                // screen is read again at full size and drawn over it (see RegionMath). Not while cropping, with the
                // original held, or with edits a patch cannot match (straighten, sharpen, vignette).
                var sharpPatch by remember { mutableStateOf<SharpPatch?>(null) }
                val patchesWanted = !cropping && !showingOriginal && !state.saving && RegionMath.isEligible(state.edit)
                LaunchedEffect(
                    patchesWanted,
                    state.edit.rotationTurns,
                    state.edit.flipHorizontal,
                    state.edit.flipVertical,
                    state.edit.crop,
                    bitmap.width,
                    bitmap.height,
                ) {
                    sharpPatch = null
                    if (!patchesWanted) return@LaunchedEffect
                    snapshotFlow { viewport.transform }.debounce(SharpPatchSettleMs).collectLatest { transform ->
                        if (!ZoomMath.isZoomed(transform)) {
                            sharpPatch = null
                            return@collectLatest
                        }
                        val width = viewport.containerWidth
                        val height = viewport.containerHeight
                        val topLeft = ZoomMath.toPhotoPoint(transform, width, height, viewport.imageWidth, viewport.imageHeight, 0f, 0f)
                        val bottomRight = ZoomMath.toPhotoPoint(transform, width, height, viewport.imageWidth, viewport.imageHeight, width, height)
                        val wanted = if (topLeft != null && bottomRight != null) {
                            RegionMath.wanted(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
                        } else {
                            null
                        }
                        // The patch that was there stays until the new one is ready, or it is known that there is none.
                        sharpPatch = if (wanted == null) null else viewModel.sharpPatch(wanted, maxOf(width, height).roundToInt())
                    }
                }
                // The crop box works on the whole photo, and a turn changes its shape: start from fit again.
                LaunchedEffect(cropTool, state.edit.rotationTurns, state.edit.flipHorizontal, state.edit.flipVertical) {
                    viewport.reset()
                }
                // In the crop tool the box and the photo are brought together (the box as large as the screen allows)
                // when the tool opens, when the crop changes from outside a gesture (an aspect, Undo, a turn) and when a
                // gesture is over. Not while a gesture is going on.
                LaunchedEffect(
                    cropping,
                    state.edit.crop,
                    state.edit.rotationTurns,
                    state.edit.flipHorizontal,
                    state.edit.flipVertical,
                    viewport.cropInteracting,
                ) {
                    if (cropping && !viewport.cropInteracting) viewport.fitToCrop(state.edit.crop, animated = true)
                }
                // Holding to see the original shows the whole photo; it goes back to the crop when the finger lifts.
                LaunchedEffect(showingOriginal) {
                    if (showingOriginal && cropTool) viewport.animateToFit()
                }

                val density = LocalDensity.current
                val grabRadius = with(density) { CropGrabRadius.toPx() }
                val touchMode = when {
                    state.saving || showingOriginal -> TouchMode.PhotoOnly
                    state.tool == EditorTool.Crop -> TouchMode.Crop
                    state.tool == EditorTool.Markup ->
                        if (state.markupMode == MarkupMode.Draw) TouchMode.MarkupDraw else TouchMode.MarkupMove
                    else -> TouchMode.PhotoOnly
                }

                // In Crop the photo is inset from the screen's edges, so that a finger on a handle there is not the
                // Back gesture, and it stays inset when zoomed in (the photo is clipped inside it). The inset eases in
                // and out as the tool opens and closes.
                val gestureEdge = WindowInsets.systemGestures.asPaddingValues().let {
                    maxOf(it.calculateLeftPadding(LayoutDirection.Ltr), it.calculateRightPadding(LayoutDirection.Ltr))
                }
                val sideInset by animateDpAsState(
                    targetValue = if (cropTool) maxOf(gestureEdge, CropMinSideInset) + CropExtraSideInset else 0.dp,
                    animationSpec = tween(durationMillis = 300),
                    label = "crop inset",
                )
                val endInset by animateDpAsState(
                    targetValue = if (cropTool) CropEndInset else 0.dp,
                    animationSpec = tween(durationMillis = 300),
                    label = "crop inset ends",
                )

                EditorViewport(
                    viewport = viewport,
                    touchMode = touchMode,
                    isToolTarget = { position ->
                        when (touchMode) {
                            TouchMode.PhotoOnly -> false
                            TouchMode.MarkupDraw -> true
                            TouchMode.Crop -> {
                                // A corner or a side is the tool's; a finger inside the box moves the photo under it.
                                val box = ZoomMath.cropBox(viewport.screenFrame(), state.edit.crop)
                                val hit = CropHitTest.at(position.x, position.y, box, grabRadius)
                                hit != null && hit != CropTouch.Move
                            }
                            TouchMode.MarkupMove -> markupItemAt(viewport, state.edit.markup, position)
                        }
                    },
                    isPinchOnTool = { middle ->
                        val chosen = state.edit.markup.filter { it.id == state.selectedMarkupId }
                        markupItemAt(viewport, chosen, middle)
                    },
                    onHoldOriginal = viewModel::setShowOriginal,
                    onCropByPhoto = viewModel::setCropByPhoto,
                    onCropByPhotoEnd = viewModel::commitChange,
                    modifier = Modifier.fillMaxSize().padding(horizontal = sideInset, vertical = endInset),
                    photo = {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (showingOriginal) null else colorFilter,
                            modifier = Modifier.fillMaxSize(),
                        )
                        sharpPatch?.let { patch ->
                            SharpPatchLayer(
                                patch = patch,
                                photoWidth = bitmap.width,
                                photoHeight = bitmap.height,
                                colorFilter = colorFilter,
                            )
                        }
                        if (!cropping && !showingOriginal) {
                            MarkupOverlay(
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height,
                                items = state.edit.markup,
                                selectedId = state.selectedMarkupId,
                                interactive = state.tool == EditorTool.Markup && !state.saving,
                                mode = state.markupMode,
                                penColor = state.penColor,
                                penWidth = state.penWidth,
                                highlighter = state.highlighter,
                                onCommitStroke = { points -> viewModel.commitStroke(points, bitmap.width.toFloat(), bitmap.height.toFloat()) },
                                onSelect = viewModel::selectMarkup,
                                onBeginGesture = viewModel::beginMarkupGesture,
                                onTransform = viewModel::transformItem,
                                onEndGesture = viewModel::commitChange,
                                zoom = { viewport.transform.scale }, // a lambda: the zoom changes every frame, the overlay must not recompose
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    },
                    overlay = {
                        if (cropping) {
                            CropOverlay(
                                viewport = viewport,
                                crop = state.edit.crop,
                                onDragCorner = viewModel::dragCropCorner,
                                onDragEdge = viewModel::dragCropEdge,
                                onDragEnd = viewModel::commitChange,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    },
                )
            }
        }
    }
}

/** Whether a screen position is on one of [items] (the same test the markup overlay uses on its own touches). */
private fun markupItemAt(viewport: EditorViewportState, items: List<MarkupItem>, position: Offset): Boolean {
    if (items.isEmpty()) return false
    val point = ZoomMath.toPhotoPoint(
        viewport.transform,
        viewport.containerWidth,
        viewport.containerHeight,
        viewport.imageWidth,
        viewport.imageHeight,
        position.x,
        position.y,
    ) ?: return false
    val fit = viewport.fitFrame()
    return MarkupMath.itemAt(items, point.x, point.y, fit.width, fit.height) != null
}

// The inset of the photo while cropping: at least this much beside the Back gesture zone, so that a handle on the
// photo's edge is easy to reach, and a little above and below it so that the handles are not cut off by the bars.
private val CropMinSideInset = 16.dp
private val CropExtraSideInset = 12.dp
private val CropEndInset = 16.dp

/** How long the zoom must hold still before the sharp patch is read. */
private const val SharpPatchSettleMs = 150L
