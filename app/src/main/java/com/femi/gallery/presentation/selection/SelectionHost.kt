package com.femi.gallery.presentation.selection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.femi.gallery.domain.model.SelectionDetails
import com.femi.gallery.presentation.viewer.DetailsSheet
import com.femi.gallery.presentation.viewer.MultiDetailsSheet

/**
 * Everything a screen needs to run selection actions: the system confirmation dialogs plus the
 * album picker for move and copy, and the info sheet for selected items. [onSuccess] runs after
 * an action finished (e.g. to leave selection mode).
 */
@Composable
fun SelectionHost(
    controller: MediaSelectionController,
    onSuccess: () -> Unit,
) {
    WriteRequestHandler(batches = controller.batches, onSuccess = onSuccess)

    val picker by controller.picker.collectAsStateWithLifecycle()
    picker?.let { request ->
        AlbumPickerSheet(
            mode = request.mode,
            onChoose = controller::choosePath,
            onDismiss = controller::dismissPicker,
        )
    }

    val details by controller.details.collectAsStateWithLifecycle()
    when (val current = details) {
        is SelectionDetails.Single -> DetailsSheet(
            details = current.details,
            onDismiss = controller::hideDetails,
        )
        is SelectionDetails.Multiple -> MultiDetailsSheet(
            summary = current.summary,
            onDismiss = controller::hideDetails,
        )
        null -> Unit
    }
}
