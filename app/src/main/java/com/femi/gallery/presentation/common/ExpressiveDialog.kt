package com.femi.gallery.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.femi.gallery.R

/** What a button in a dialog is for; set by [ExpressiveAlertDialog] around each button slot, so a button needs no argument for it. */
internal enum class DialogButtonRole { Neutral, Confirm, Dismiss }

private val LocalDialogButtonRole = compositionLocalOf { DialogButtonRole.Neutral }
private val LocalDialogDestructive = compositionLocalOf { false }

/**
 * An [AlertDialog] with the app's expressive look, for every dialog in the app (a source test makes sure that no plain
 * one is left): a round tonal icon above a centred title when there is an icon, and buttons that are filled and
 * tonal pills which change shape while pressed (see [ExpressiveDialogButton]).
 *
 * @param destructive for a dialog that throws something away: the icon and the confirm button turn to the error colours,
 * and a warning icon is shown when no [icon] is given.
 */
@Composable
fun ExpressiveAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val shownIcon = icon ?: if (destructive) Icons.Outlined.Warning else null
    CompositionLocalProvider(LocalDialogDestructive provides destructive) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = {
                GatedHapticsInWindow {
                    CompositionLocalProvider(LocalDialogButtonRole provides DialogButtonRole.Confirm) { confirmButton() }
                }
            },
            modifier = modifier,
            dismissButton = dismissButton?.let { dismiss ->
                {
                    GatedHapticsInWindow {
                        CompositionLocalProvider(LocalDialogButtonRole provides DialogButtonRole.Dismiss) { dismiss() }
                    }
                }
            },
            icon = shownIcon?.let { vector -> { DialogIcon(vector, destructive) } },
            title = title?.let { slot -> { GatedHapticsInWindow { slot() } } },
            text = text?.let { slot -> { GatedHapticsInWindow { slot() } } },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            properties = properties,
        )
    }
}

@Composable
private fun DialogIcon(icon: ImageVector, destructive: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(56.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(56.dp).padding(14.dp),
        )
    }
}

/**
 * A button of a dialog. In [ExpressiveAlertDialog] the confirm one is a filled pill (the error colours in a destructive
 * dialog), the dismiss one a tonal pill, and both change shape as they are pressed and give a tap; anywhere else it is
 * a plain text button. Takes the same arguments as the `TextButton` it replaces.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveDialogButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val role = LocalDialogButtonRole.current
    val destructive = LocalDialogDestructive.current
    val haptic = LocalHapticFeedback.current
    val clicked: () -> Unit = {
        haptic.performHapticFeedback(if (role == DialogButtonRole.Confirm) HapticFeedbackType.Confirm else HapticFeedbackType.ContextClick)
        onClick()
    }
    when (role) {
        DialogButtonRole.Confirm -> Button(
            onClick = clicked,
            modifier = modifier,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            colors = if (destructive) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
            content = content,
        )
        DialogButtonRole.Dismiss -> FilledTonalButton(
            onClick = clicked,
            modifier = modifier,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            content = content,
        )
        DialogButtonRole.Neutral -> TextButton(onClick = clicked, modifier = modifier, enabled = enabled, content = content)
    }
}

/**
 * Reusable Material 3 Expressive loading/progress dialog with live progress and an optional Cancel
 * pill button, shared across large shares and multi-item batch actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveProgressDialog(
    icon: ImageVector,
    title: String,
    message: String? = null,
    done: Int = 0,
    total: Int = 0,
    destructive: Boolean = false,
    onCancel: (() -> Unit)? = null,
    cancelLabel: String = stringResource(R.string.picker_cancel),
) {
    ExpressiveAlertDialog(
        onDismissRequest = { onCancel?.invoke() },
        confirmButton = {},
        dismissButton = onCancel?.let { cancel ->
            {
                ExpressiveDialogButton(onClick = cancel) {
                    Text(cancelLabel)
                }
            }
        },
        icon = icon,
        destructive = destructive,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (total > 0) {
                    val progress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LoadingIndicator()
                }
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = onCancel != null,
            dismissOnClickOutside = false,
        ),
    )
}
