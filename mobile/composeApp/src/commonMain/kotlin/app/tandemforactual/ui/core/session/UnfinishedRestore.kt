package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.RESTORE_UNFINISHED_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_restore_unfinished
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Runs a restore with a note saved beside it, so one the app was stopped in is reported at the next start. A note from an
 * earlier one stays unless [restoreSucceeded] or the person closes its message.
 */
internal suspend fun TandemMobileSession.notingRestore(restore: suspend () -> Unit) {
    val earlier = unfinishedRestoreNoted()
    expectedResult { preferencesStore?.putValue(RESTORE_UNFINISHED_KEY, "true") }
    try {
        restore()
    } finally {
        if (!earlier) withContext(NonCancellable) { forgetUnfinishedRestore() }
    }
}

internal suspend fun TandemMobileSession.restoreSucceeded() {
    forgetUnfinishedRestore()
    val message = uiText(Res.string.backup_restore_unfinished)
    transactions.undoNotices.filter { it.message == message }.forEach { transactions.dismissUndoNotice(it.id) }
}

internal suspend fun TandemMobileSession.reportUnfinishedRestore() {
    val message = uiText(Res.string.backup_restore_unfinished)
    if (pickedBackup.restoring != null || !unfinishedRestoreNoted()) return
    if (transactions.undoNotices.any { it.message == message }) return
    transactions.showNotice(message, "", InlineMessageKind.WARNING) {
        // The note of a restore running now is its own to remove.
        if (pickedBackup.restoring == null) forgetUnfinishedRestore()
    }
}

private suspend fun TandemMobileSession.unfinishedRestoreNoted(): Boolean =
    expectedResult { preferencesStore?.read()?.get(RESTORE_UNFINISHED_KEY) }.getOrNull() != null

private suspend fun TandemMobileSession.forgetUnfinishedRestore() {
    expectedResult { preferencesStore?.remove(RESTORE_UNFINISHED_KEY) }
}
