package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.RestoredBudget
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
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import app.tandemforactual.ui.generated.resources.backup_restored_extras_locked
import app.tandemforactual.ui.generated.resources.backup_restored_without_extras
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One page's restores: they run on after it is left, show how far they got and say how they ended. */
internal class RestoreRun(
    private val state: AppState,
    private val session: TandemMobileSession,
    private val held: HeldBackup,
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
    ) {
        val count = restoredExtras(budgetId, backup)
        if (count > 0 || backup.extras.isEmpty()) state.restorePlanningInputs(budgetId, backup.planningInputs)
        if (count == 0) {
            tell(uiText(Res.string.backup_nothing_restored), InlineMessageKind.ERROR)
        } else {
            session.restoreSucceeded()
            tell(pluralUiText(Res.plurals.backup_restored_extras, count, formatInteger(count)), InlineMessageKind.SUCCESS)
        }
    }

    /** An encrypted budget's extras go only into its own vault, which [password] makes; main storage never holds them. */
    suspend fun intoNewBudget(
        restored: RestoredBudget,
        backup: OpenedBackup.Contents,
        password: String,
    ) {
        // Locked before anything is written, so it stays so without a vault too.
        if (restored.encrypted) session.openedVaults += restored.budgetId
        if (backup.extras.isEmpty() || newBudgetExtras(restored, backup, password) > 0) {
            state.restorePlanningInputs(restored.budgetId, backup.planningInputs)
            session.restoreSucceeded()
            // Never on the page: opening the restored budget leaves it.
            announce(uiText(Res.string.backup_restored_as_new, restored.name), InlineMessageKind.SUCCESS)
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
            counted { session.restoreIntoNewVault(restored.budgetId, password, backup.extras, progress(backup)) }
        } else {
            restoredExtras(restored.budgetId, backup)
        }

    private suspend fun restoredExtras(
        budgetId: String,
        backup: OpenedBackup.Contents,
    ): Int = counted { session.planning.restore(budgetId, backup.extras, progress(backup)) }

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
