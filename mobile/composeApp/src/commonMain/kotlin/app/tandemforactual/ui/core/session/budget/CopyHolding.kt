package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetCopyEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.holdDoneWrites
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.core.session.expectedResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Runs [sync] for a caller without a session, as background sync is, then holds for review each change marked done that
 * a copy replaced on the way doesn't have: once the sync's time has moved on, nothing looks for it.
 */
suspend fun <T> LocalBudgetRepository.holdingLostWithCopy(
    client: TandemApiClient,
    budgetId: String,
    password: String?,
    sync: suspend () -> T,
): T {
    val since = readSyncState(budgetId)?.lastSyncedAtEpochMs
    return holdingAfter({ since?.let { holdNotInNewCopy(client, budgetId, password, it) } }, sync)
}

/** Runs [hold] after [sync] however it ends, as a failed one can have moved the time on too. A failing [sync] is what the caller sees. */
internal suspend fun <T> holdingAfter(
    hold: suspend () -> Unit,
    sync: suspend () -> T,
): T {
    var failed = true
    try {
        return sync().also { failed = false }
    } finally {
        withContext(NonCancellable) {
            val held = expectedResult { hold() }
            if (!failed) held.getOrThrow()
        }
    }
}

internal suspend fun LocalBudgetRepository.holdNotInNewCopy(
    client: TandemApiClient,
    budgetId: String,
    password: String?,
    since: Long,
): Int =
    holdDoneWrites(budgetId, since) { write ->
        val answer = expectedResult { client.budgetCopyEdit(budgetId, write.operationId, password, write.updatedAtEpochMs) }
        answer.getOrNull() == CopyEdit.UNKNOWN
    }
