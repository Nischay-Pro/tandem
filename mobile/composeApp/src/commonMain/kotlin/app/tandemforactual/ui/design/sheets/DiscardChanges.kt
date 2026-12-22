@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.discard_changes_confirm
import app.tandemforactual.ui.generated.resources.discard_changes_dismiss
import app.tandemforactual.ui.generated.resources.discard_changes_message
import app.tandemforactual.ui.generated.resources.discard_changes_title
import org.jetbrains.compose.resources.stringResource

/** Asks before an editor closes and loses what was typed into it. */
@Composable
internal fun DiscardChangesDialog(
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.discard_changes_title),
        message = stringResource(Res.string.discard_changes_message),
        confirmLabel = stringResource(Res.string.discard_changes_confirm),
        dismissLabel = stringResource(Res.string.discard_changes_dismiss),
        onDismissRequest = onKeepEditing,
        onConfirm = onDiscard,
    )
}

/** A close action that runs [onDiscard] straight away when nothing changed, and only after [DiscardChangesDialog] otherwise. */
@Composable
internal fun rememberDiscardChangesGuard(
    hasChanges: Boolean,
    onDiscard: () -> Unit,
): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    val changed by rememberUpdatedState(hasChanges)
    val discard by rememberUpdatedState(onDiscard)
    if (asking) {
        DiscardChangesDialog(onKeepEditing = { asking = false }) {
            asking = false
            discard()
        }
    }
    return remember { { if (changed) asking = true else discard() } }
}

/**
 * [rememberDiscardChangesGuard] for a form that starts over when [key] changes: it asks once [fields] differ from how they
 * started. [saved] must say whether the form keeps its fields with rememberSaveable, so both survive a restart or neither does.
 */
@Composable
internal fun rememberFormDiscardGuard(
    key: Any?,
    fields: List<Any?>,
    saved: Boolean = false,
    onDiscard: () -> Unit,
): () -> Unit {
    val current = fields.toString()
    val initial = if (saved) rememberSaveable(key) { current } else remember(key) { current }
    return rememberDiscardChangesGuard(current != initial, onDiscard)
}
