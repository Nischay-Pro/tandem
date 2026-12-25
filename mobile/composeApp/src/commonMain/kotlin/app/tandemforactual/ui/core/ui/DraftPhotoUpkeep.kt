@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.receiptPhotoAction
import app.tandemforactual.ui.core.session.planning.removeDraftPhoto
import app.tandemforactual.ui.core.session.planning.saveDraftPhoto
import app.tandemforactual.ui.core.session.planning.sweepDraftPhotos
import app.tandemforactual.ui.core.session.transactions.draftSaved
import app.tandemforactual.ui.core.state.AppState

/**
 * Keeps the draft's photo on the device, in one ordered sequence per change of the form so that no step runs beside
 * another: first the photo is stored under the current id once there is somewhere to keep it (an encrypted budget's
 * waits in memory until the budget is open, and moves with the draft when a refused try gives it a new id), then the
 * photo of an id that is gone without an entry having been written is removed, then, at start and whenever an encrypted
 * budget's database opens, every other draft's photo is swept. Nothing is stored while a Save runs, which stores the
 * photo with the entry and drops the draft copy itself, nor once the entry exists.
 */
@Composable
internal fun DraftPhotoUpkeep(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(mobileSession, state) {
        var previous: DraftKey? = null
        var swept = false
        var sweptBound: String? = null
        snapshotFlow {
            Triple(
                DraftKey(state.selectedBudgetId, state.newTransactionSubmissionId),
                state.transactionReceiptPhoto,
                Triple(mobileSession.boundEncryptedBudgetId, mobileSession.isSavingTransaction, mobileSession.encryptedStorageRequired),
            )
        }.collect { (draft, photo, status) ->
            val safe = mobileSession.keep(draft, photo)
            if (safe) previous?.takeIf { it != draft }?.let { mobileSession.dropIfUnsaved(it) }
            if (safe || previous == null) previous = draft
            if (!swept || sweptBound != status.first) {
                swept = true
                sweptBound = status.first
                mobileSession.sweepDraftPhotos(draft.budgetId, draft.id)
            }
        }
    }
}

private data class DraftKey(
    val budgetId: String,
    val id: String,
)

/** Stores [photo] under [draft] and says whether an earlier copy may go: it is stored now, or there is nothing to store. */
private suspend fun TandemMobileSession.keep(
    draft: DraftKey,
    photo: ByteArray?,
): Boolean =
    when {
        photo == null || draft.id.isBlank() -> true
        isSavingTransaction -> false
        isSaved(draft) -> true
        else -> !isSavingTransaction && saveDraftPhoto(draft.budgetId, draft.id, photo)
    }

private suspend fun TandemMobileSession.isSaved(draft: DraftKey): Boolean =
    receiptPhotoAction(false) { transactions.draftSaved(draft.budgetId, draft.id) == true }

private suspend fun TandemMobileSession.dropIfUnsaved(gone: DraftKey) {
    if (gone.id.isBlank()) return
    if (!isSaved(gone)) removeDraftPhoto(gone.budgetId, gone.id)
}
