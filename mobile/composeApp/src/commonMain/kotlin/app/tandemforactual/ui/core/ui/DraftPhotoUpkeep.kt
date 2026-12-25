@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.removeDraftPhoto
import app.tandemforactual.ui.core.session.planning.saveDraftPhoto
import app.tandemforactual.ui.core.session.planning.sweepDraftPhotos
import app.tandemforactual.ui.core.session.transactions.draftSaved
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.flow.collectLatest

/**
 * Keeps the draft's photo on the device, drops a draft's photo once its id is gone without an entry having been written
 * (discarded, or the session reset), and sweeps every other draft's photo at start and whenever an encrypted budget's
 * database opens. A written entry's photo is removed when it is stored with the entry, and never kept again.
 */
@Composable
internal fun DraftPhotoUpkeep(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    DraftPhotoKeeper(state, mobileSession)
    LaunchedEffect(mobileSession, mobileSession.boundEncryptedBudgetId) {
        mobileSession.sweepDraftPhotos(state.selectedBudgetId, state.newTransactionSubmissionId)
    }
    LaunchedEffect(mobileSession, state) {
        var previous = state.selectedBudgetId to state.newTransactionSubmissionId
        snapshotFlow { state.selectedBudgetId to state.newTransactionSubmissionId }.collect { current ->
            val (budgetId, id) = previous
            previous = current
            val gone = id.isNotBlank() && current.second != id
            if (gone && mobileSession.transactions.draftSaved(budgetId, id) != true) mobileSession.removeDraftPhoto(budgetId, id)
        }
    }
}

/**
 * Stores the form's photo under the draft's id once there is somewhere to keep it: an encrypted budget's photo waits in
 * memory until the budget is open, and moves with the draft when a refused try gives it a new id. Not while a Save runs,
 * which stores the photo with the entry and drops the draft copy itself.
 */
@Composable
private fun DraftPhotoKeeper(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(mobileSession, state) {
        snapshotFlow {
            Triple(
                state.selectedBudgetId to state.newTransactionSubmissionId,
                state.transactionReceiptPhoto,
                listOf(mobileSession.boundEncryptedBudgetId, mobileSession.isSavingTransaction, mobileSession.encryptedStorageRequired),
            )
        }.collectLatest { (draft, photo, _) ->
            val (budgetId, id) = draft
            if (photo == null || id.isBlank() || mobileSession.isSavingTransaction) return@collectLatest
            if (mobileSession.transactions.draftSaved(budgetId, id) != true) mobileSession.saveDraftPhoto(budgetId, id, photo)
        }
    }
}
