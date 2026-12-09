package com.femi.gallery.presentation.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.player.PlayerTime
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveChip
import com.femi.gallery.presentation.common.ExpressiveDialogButton

/**
 * Asked when a video that was not finished is opened (and the "Resume playback" setting is "Ask me"): carry on from
 * [savedMs], or start over. "Don't ask again" makes whichever is chosen the setting. Leaving the dialog (back, or a
 * tap outside) opens nothing.
 */
@Composable
internal fun ResumeDialog(
    savedMs: Long,
    onChoose: (continueFromSaved: Boolean, dontAskAgain: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var dontAskAgain by rememberSaveable { mutableStateOf(false) }
    ExpressiveAlertDialog(
        icon = Icons.Outlined.History,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.resume_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.resume_dialog_body, PlayerTime.format(savedMs)))
                Row {
                    ExpressiveChip(
                        label = stringResource(R.string.resume_dont_ask),
                        selected = dontAskAgain,
                        onClick = { dontAskAgain = !dontAskAgain },
                    )
                }
            }
        },
        confirmButton = {
            ExpressiveDialogButton(onClick = { onChoose(true, dontAskAgain) }) {
                Text(stringResource(R.string.resume_continue))
            }
        },
        dismissButton = {
            ExpressiveDialogButton(onClick = { onChoose(false, dontAskAgain) }) {
                Text(stringResource(R.string.resume_start_over))
            }
        },
    )
}
