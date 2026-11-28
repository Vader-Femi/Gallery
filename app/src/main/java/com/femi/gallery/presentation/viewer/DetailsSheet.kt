package com.femi.gallery.presentation.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.model.MediaDetails
import com.femi.gallery.domain.model.SelectionSummary
import com.femi.gallery.presentation.common.ExpressiveBottomSheet
import com.femi.gallery.presentation.common.SheetHeader
import com.femi.gallery.presentation.common.segmentPosition
import com.femi.gallery.presentation.common.segmentShape
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Modal bottom sheet used for phones and compact portrait screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsSheet(
    details: MediaDetails,
    onDismiss: () -> Unit,
    scrollToBottom: Boolean = false,
) {
    ExpressiveBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = stringResource(R.string.details_title), icon = Icons.Outlined.Info)
        DetailsContent(
            details = details,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            scrollToBottom = scrollToBottom,
        )
    }
}

/** Docked side panel used for tablets, foldables, and wide landscape screens. */
@Composable
fun DetailsPanel(
    details: MediaDetails,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    scrollToBottom: Boolean = false,
) {
    Surface(
        modifier = modifier
            .width(360.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f),
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.details_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.editor_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            DetailsContent(
                details = details,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                scrollToBottom = scrollToBottom,
            )
        }
    }
}

@Composable
fun DetailsContent(
    details: MediaDetails,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    scrollToBottom: Boolean = false,
) {
    val context = LocalContext.current
    val item = details.item
    val formatter = remember {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
    }
    val taken = remember(item.dateTakenMillis, formatter) {
        formatter.format(Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()))
    }

    LaunchedEffect(scrollToBottom, details.detectedText) {
        if (scrollToBottom && !details.detectedText.isNullOrBlank()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // The facts are collected first, so that each can be drawn as a part of one segmented group.
        val rows = mutableListOf<Pair<String, String>>()
        fun row(label: String, value: String) {
            rows += label to value
        }
        row(stringResource(R.string.details_file), item.displayName)
        row(stringResource(R.string.details_taken), taken)
        if (item.relativePath.isNotEmpty()) {
            row(stringResource(R.string.details_folder), item.relativePath)
        }
        if (item.width > 0 && item.height > 0) {
            row(stringResource(R.string.details_resolution), formatResolution(item.width, item.height))
        }
        row(stringResource(R.string.details_size), Formatter.formatShortFileSize(context, item.sizeBytes))
        if (item.isVideo && item.durationMillis > 0) {
            row(stringResource(R.string.details_duration), formatDuration(item.durationMillis))
        }
        if (item.isVideo && details.fps != null && details.fps > 0.0) {
            row(stringResource(R.string.details_framerate), formatFps(details.fps))
        }
        details.camera?.let { row(stringResource(R.string.details_camera), it) }

        val settings = listOfNotNull(
            details.aperture?.let { String.format(Locale.US, "f/%.1f", it) },
            details.exposureSeconds?.let(::formatExposure),
            details.iso?.let { "ISO $it" },
            details.focalLengthMm?.let { String.format(Locale.US, "%.1f mm", it) },
        )
        if (settings.isNotEmpty()) {
            row(stringResource(R.string.details_settings), settings.joinToString("  ·  "))
        }
        if (details.latitude != null && details.longitude != null) {
            row(
                stringResource(R.string.details_location),
                String.format(Locale.US, "%.5f, %.5f", details.latitude, details.longitude),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                DetailCard(label, value, segmentShape(segmentPosition(index, rows.size)))
            }
        }

        if (!details.detectedText.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(if (item.isVideo) R.string.details_detected_text_video else R.string.details_detected_text),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    SelectionContainer {
                        Text(
                            text = details.detectedText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Media text", details.detectedText))
                            Toast.makeText(context, R.string.text_copied, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_copy_text))
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiDetailsSheet(
    summary: SelectionSummary,
    onDismiss: () -> Unit,
) {
    ExpressiveBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = stringResource(R.string.details_title), icon = Icons.Outlined.Info)
        MultiDetailsContent(
            summary = summary,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        )
    }
}

@Composable
fun MultiDetailsContent(
    summary: SelectionSummary,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    val dateRange = remember(summary.earliestDateMillis, summary.latestDateMillis) {
        formatDateRange(summary.earliestDateMillis, summary.latestDateMillis)
    }
    val itemsText = when {
        summary.photoCount > 0 && summary.videoCount > 0 -> {
            val photos = pluralStringResource(R.plurals.details_photos_count, summary.photoCount, summary.photoCount)
            val videos = pluralStringResource(R.plurals.details_videos_count, summary.videoCount, summary.videoCount)
            stringResource(R.string.details_items_mixed, summary.totalCount, photos, videos)
        }
        summary.photoCount > 0 -> pluralStringResource(R.plurals.details_photos_count, summary.photoCount, summary.photoCount)
        summary.videoCount > 0 -> pluralStringResource(R.plurals.details_videos_count, summary.videoCount, summary.videoCount)
        else -> pluralStringResource(R.plurals.album_item_count, summary.totalCount, summary.totalCount)
    }

    val rows = mutableListOf<Pair<String, String>>()
    fun row(label: String, value: String) {
        rows += label to value
    }
    row(stringResource(R.string.details_items), itemsText)
    row(stringResource(R.string.details_taken), dateRange)
    row(stringResource(R.string.details_size), Formatter.formatShortFileSize(context, summary.totalSizeBytes))
    if (summary.totalVideoDurationMillis > 0L) {
        row(stringResource(R.string.details_duration), formatDuration(summary.totalVideoDurationMillis))
    }
    if (summary.folders.isNotEmpty()) {
        val maxShown = 5
        val displayed = summary.folders.take(maxShown)
        val remaining = summary.folders.size - displayed.size
        val folderText = if (remaining > 0) {
            displayed.joinToString("\n") + "\n" + stringResource(R.string.details_more_folders, remaining)
        } else {
            displayed.joinToString("\n")
        }
        row(
            stringResource(if (summary.folders.size == 1) R.string.details_folder else R.string.details_folders),
            folderText,
        )
    }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                DetailCard(label, value, segmentShape(segmentPosition(index, rows.size)))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One fact about the photo, as a card; its corners say where it is in the group. */
@Composable
private fun DetailCard(label: String, value: String, shape: Shape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
