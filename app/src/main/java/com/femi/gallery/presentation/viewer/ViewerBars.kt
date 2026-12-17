package com.femi.gallery.presentation.viewer

import com.femi.gallery.presentation.common.GatedDropdownMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.presentation.common.springyPress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.femi.gallery.presentation.common.surfaceContainerBar

/** One action of the viewer's bottom bar, or of its "more" menu. */
internal class ViewerAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * A button of the viewer's bars in the app's expressive style: a tonal container (a pill, or a circle when it is as
 * wide as it is tall) that gets a little smaller under the finger, with a click as it is pressed. The click goes
 * through `LocalHapticFeedback`, so it follows the "Expressive haptics" setting. [contentDescription] is what a screen
 * reader says: the icon is the only thing on the button. A button that is not [enabled] is dimmed and takes no touch.
 */
@Composable
internal fun ViewerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 48.dp,
    height: Dp = 48.dp,
    shape: Shape = CircleShape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 24.dp,
    haptic: HapticFeedbackType = HapticFeedbackType.ContextClick,
    enabled: Boolean = true,
) {
    val feedback = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            feedback.performHapticFeedback(haptic)
            onClick()
        },
        enabled = enabled,
        interactionSource = interaction,
        shape = shape,
        color = containerColor,
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        modifier = modifier
            .size(width = width, height = height)
            .springyPress(interaction),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize))
        }
    }
}

/** The top bar of the viewer: a tonal bar with a round Back button and the date of the photo. */
@Composable
internal fun ViewerTopBar(item: MediaItem, onBack: () -> Unit) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · h:mm a", Locale.getDefault()) }
    val title = remember(item.dateTakenMillis) {
        Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()).format(formatter)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerBar) // opaque: the photo never shows through
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ViewerIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.viewer_back),
            onClick = onBack,
        )
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The bottom bar of the viewer: a tonal bar with a tonal pill for each action, and a "more" pill that opens a rounded
 * menu (the same menu as the Settings choosers) for the rest.
 */
@Composable
internal fun ViewerActionBar(primaryActions: List<ViewerAction>, overflowActions: List<ViewerAction> = emptyList()) {
    var moreExpanded by remember { mutableStateOf(false) }
    val feedback = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerBar) // opaque, like the top bar
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        primaryActions.forEach { action ->
            ViewerIconButton(
                icon = action.icon,
                contentDescription = action.label,
                onClick = action.onClick,
                width = ActionButtonWidth,
            )
        }

        if (overflowActions.isNotEmpty()) {
            Box {
                ViewerIconButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.action_more),
                    onClick = { moreExpanded = true },
                    width = ActionButtonWidth,
                )
                GatedDropdownMenu(
                    expanded = moreExpanded,
                    onDismissRequest = { moreExpanded = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.widthIn(min = 240.dp),
                ) {
                    overflowActions.forEach { action ->
                        DropdownMenuItem(
                            text = { Text(action.label) },
                            onClick = {
                                feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                moreExpanded = false
                                action.onClick()
                            },
                            leadingIcon = { Icon(action.icon, contentDescription = null) },
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
        }
    }
}

private val ActionButtonWidth = 64.dp
