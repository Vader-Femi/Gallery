package com.femi.gallery.presentation.selection

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.femi.gallery.R
import com.femi.gallery.domain.model.AlbumPaths
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveBottomSheet
import com.femi.gallery.presentation.common.ExpressiveDialogButton
import com.femi.gallery.presentation.common.SheetHeader
import com.femi.gallery.presentation.common.segmentPosition
import com.femi.gallery.presentation.common.segmentShape
import com.femi.gallery.presentation.common.springyPress

/** Bottom sheet for choosing the album to move or copy to, with a "New album" option. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerSheet(
    mode: PickerMode,
    onChoose: (relativePath: String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: AlbumPickerViewModel = hiltViewModel(),
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val handleChoose by androidx.compose.runtime.rememberUpdatedState(onChoose)

    ExpressiveBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(
            title = stringResource(if (mode == PickerMode.Move) R.string.picker_move_title else R.string.picker_copy_title),
            icon = Icons.Outlined.DriveFileMove,
        )
        LazyColumn(
            modifier = Modifier.navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // The way to a new album stands out from the albums: a tonal primary card, with a gap under it.
            item(key = "new") {
                PickerRow(
                    onClick = { creating = true },
                    leading = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    title = stringResource(R.string.picker_new_album),
                    subtitle = null,
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    leadingColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            itemsIndexed(albums, key = { _, album -> album.bucketId }, contentType = { _, _ -> "album_picker_row" }) { index, album ->
                val handleRowClick: () -> Unit = remember(album.bucketId) { { handleChoose(album.relativePath) } }
                PickerRow(
                    onClick = handleRowClick,
                    leading = {
                        AsyncImage(
                            model = album.coverUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp),
                        )
                    },
                    title = album.name.ifEmpty { stringResource(R.string.album_unnamed) },
                    subtitle = pluralStringResource(R.plurals.album_item_count, album.itemCount, album.itemCount),
                    shape = segmentShape(segmentPosition(index, albums.size)),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    leadingColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }

    if (creating) {
        NameDialog(
            title = stringResource(R.string.picker_new_album),
            confirmLabel = stringResource(R.string.picker_create),
            initialName = "",
            onConfirm = { name -> onChoose(AlbumPaths.newAlbumPath(name)) },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun PickerRow(
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    leadingColor: Color,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        interactionSource = interaction,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .fillMaxWidth()
            .springyPress(interaction),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(leadingColor),
                contentAlignment = Alignment.Center,
            ) { leading() }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

/** Asks for an album name; the confirm button stays disabled until the name is usable. */
@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (cleanName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initialName) }
    val cleanName = AlbumPaths.sanitizeName(text)

    ExpressiveAlertDialog(
        icon = Icons.Outlined.Edit,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.picker_album_name)) },
            )
        },
        confirmButton = {
            ExpressiveDialogButton(enabled = cleanName != null, onClick = { cleanName?.let(onConfirm) }) { Text(confirmLabel) }
        },
        dismissButton = { ExpressiveDialogButton(onClick = onDismiss) { Text(stringResource(R.string.picker_cancel)) } },
    )
}
