package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.RestoreProgress
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.notingRestore
import app.tandemforactual.ui.core.session.planning.endedByErase
import app.tandemforactual.ui.core.session.restoreIntoNewVault
import app.tandemforactual.ui.core.session.restoreSucceeded
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.restorePlanningInputs
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_nothing_restored
import app.tandemforactual.ui.generated.resources.backup_photos_not_restored
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import app.tandemforactual.ui.generated.resources.backup_restored_extras_locked
import app.tandemforactual.ui.generated.resources.backup_restored_without_extras
import app.tandemforactual.ui.generated.resources.backup_two_sentences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One page's restores: they run on after it is left, show how far they got and say how they ended. */
internal class RestoreRun(
    private val state: AppState,
    private val session: TandemMobileSession,
    val held: HeldBackup,
    private val lasting: CoroutineScope,
    private val report: (Pair<UiText, InlineMessageKind>) -> Unit,
) {
    private var stoppableJob: Job? = null
    var onScreen = true
        private set

    fun start(
        total: Int,
        stoppable: Boolean,
        done: () -> Unit = {},
        restore: suspend () -> Unit,
    ) {
        held.restoring = RestoreProgress(0, total)
        // Erasing the device ends it, so it can't write back into the emptied database.
        val began = budgetErasures.value
        val job =
            lasting.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    endedByErase(began) { session.notingRestore(restore) }
                } finally {
                    done()
                    held.restoring = null
                }
            }
        if (stoppable) stoppableJob = job
    }

    fun cancel() {
        stoppableJob?.cancel()
    }

    /** The page is gone: a restore that hasn't started uploading stops, anything further along finishes and reports. */
    fun leave(uploading: Boolean) {
        onScreen = false
        if (!uploading) cancel()
    }

    /** On the page while it is there, else as [announce] does. */
    fun tell(
        message: UiText,
        kind: InlineMessageKind,
    ) {
        if (onScreen) report(message to kind) else announce(message, kind)
    }

    /** In a notice wherever the person is, which stays until it is closed. */
    private fun announce(
        message: UiText,
        kind: InlineMessageKind,
    ) {
        session.transactions.showNotice(message, state.selectedBudgetId, kind) {}
    }

    suspend fun extrasOnly(
        budgetId: String,
        backup: OpenedBackup.Contents,
        photosMissing: Int,
    ) {
        val count = restoredExtras(budgetId, backup)
        if (count > 0 || backup.extras.isEmpty()) state.restorePlanningInputs(budgetId, backup.planningInputs)
        if (count == 0) {
            tell(uiText(Res.string.backup_nothing_restored), InlineMessageKind.ERROR)
        } else {
            session.restoreSucceeded()
            val done = pluralUiText(Res.plurals.backup_restored_extras, count, formatInteger(count))
            tell(withMissing(done, photosMissing), restoredKind(photosMissing))
        }
    }

    /** An encrypted budget's extras go only into its own vault, which [password] makes; main storage never holds them. */
    suspend fun intoNewBudget(
        restored: RestoredBudget,
        backup: OpenedBackup.Contents,
        password: String,
        photosMissing: Int,
    ) {
        // Locked before anything is written, so it stays so without a vault too.
        if (restored.encrypted) session.openedVaults += restored.budgetId
        if (backup.extras.isEmpty() || newBudgetExtras(restored, backup, password) > 0) {
            state.restorePlanningInputs(restored.budgetId, backup.planningInputs)
            session.restoreSucceeded()
            // Never on the page: opening the restored budget leaves it.
            val done = uiText(Res.string.backup_restored_as_new, restored.name)
            announce(withMissing(done, photosMissing), restoredKind(photosMissing))
        } else {
            val message =
                if (restored.encrypted) Res.string.backup_restored_extras_locked else Res.string.backup_restored_without_extras
            announce(uiText(message, restored.name), InlineMessageKind.WARNING)
        }
    }

    private suspend fun newBudgetExtras(
        restored: RestoredBudget,
        backup: OpenedBackup.Contents,
        password: String,
    ): Int =
        if (restored.encrypted) {
            counted { session.restoreIntoNewVault(restored.budgetId, password, backup.extras, backup.photoFiles, progress(backup)) }
        } else {
            restoredExtras(restored.budgetId, backup)
        }

    private suspend fun restoredExtras(
        budgetId: String,
        backup: OpenedBackup.Contents,
    ): Int = counted { session.planning.restore(budgetId, backup.extras, backup.photoFiles, progress(backup)) }

    private fun progress(backup: OpenedBackup.Contents): (Int) -> Unit = { held.restoring = RestoreProgress(it, backup.extras.size) }

    /** How many [restore] wrote; a failed one wrote none. */
    private suspend fun counted(restore: suspend () -> Int): Int =
        try {
            restore()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            0
        }
}

private fun withMissing(
    done: UiText,
    photos: Int,
): UiText =
    if (photos == 0) {
        done
    } else {
        joined(listOf(done, pluralUiText(Res.plurals.backup_photos_not_restored, photos, formatInteger(photos))))
    }

private fun restoredKind(photosMissing: Int) = if (photosMissing == 0) InlineMessageKind.SUCCESS else InlineMessageKind.WARNING

/** Restores only the extras of [backup], whose photos [unpack] first brings out of the held file. */
internal suspend fun RestoreRun.extrasWithPhotos(
    budgetId: String,
    backup: OpenedBackup.Contents,
    unpack: suspend (made: (OpenedBackup) -> Unit) -> Unit,
) {
    var unpacked: OpenedBackup? = null
    try {
        try {
            unpack { unpacked = it }
        } finally {
            held.forget()
        }
        val ready = checkNotNull(unpacked)
        if (ready is OpenedBackup.Contents) {
            extrasOnly(budgetId, ready, backup.photosMissing)
        } else {
            tell(unreadableText(ready), InlineMessageKind.ERROR)
        }
    } finally {
        (unpacked as? OpenedBackup.Contents)?.let(BackupArchive::discardPhotos)
    }
}

/** Sentences shown as one message. */
internal fun joined(sentences: List<UiText>): UiText = sentences.reduce { all, next -> uiText(Res.string.backup_two_sentences, all, next) }
