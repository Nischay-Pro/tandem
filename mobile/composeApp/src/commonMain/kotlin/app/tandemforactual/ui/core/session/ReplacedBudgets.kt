package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.ui.core.BUDGET_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.FILE_NEEDS_UPLOAD_ERROR_CODE
import app.tandemforactual.ui.core.session.budget.holdLostInPlace
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES

/**
 * Budgets saved here that the signed-in server no longer has, such as after a reset in Actual. Their edits stay on this
 * device, unsent. [serverBudgetIds] is null until the server has listed its budgets.
 */
internal class ReplacedBudgets(
    private val serverBudgetIds: () -> Set<String>?,
) {
    private var reported by mutableStateOf<Set<String>>(emptySet())
    private var reached by mutableStateOf<Set<String>>(emptySet())

    operator fun contains(budgetId: String): Boolean =
        budgetId in reported || (budgetId !in reached && serverBudgetIds()?.let { budgetId !in it } == true)

    /** Notes [budgetId] when [errorCode] says the server no longer has it; false for any other failure. */
    fun report(
        budgetId: String,
        errorCode: String?,
    ): Boolean {
        val replaced = errorCode in REPLACED_BUDGET_ERROR_CODES
        if (replaced) {
            reported = reported + budgetId
            reached = reached - budgetId
        }
        return replaced
    }

    /** A sync reached [budgetId], so the server has it even when its last list, read earlier, doesn't. */
    fun found(budgetId: String) {
        reported = reported - budgetId
        reached = reached + budgetId
    }

    /** The server's own list decides again. */
    fun listed() = forget()

    /** What was learned under one sign-in says nothing about what another may open. */
    fun forget() {
        reported = emptySet()
        reached = emptySet()
    }
}

/** Saved budgets the server no longer has that still hold edits Actual never got, queued or only in their copy. */
internal suspend fun TandemMobileSession.budgetsKeepingChanges(): Set<String> {
    val unsent = unsentBudgetIds()
    val gone = cachedBudgets.map { it.budgetId }.filterTo(mutableSetOf()) { it in replacedBudgets }
    return gone.intersect(unsent) + changedCopies(gone).stranded
}

private suspend fun TandemMobileSession.unsentBudgetIds(): Set<String> =
    expectedResult {
        listOfNotNull(mainStorage, budgetStorage).flatMapTo(mutableSetOf()) { it.repository.budgetsWithUnresolvedWrites() } +
            vaultsWithUnsentEdits()
    }.getOrDefault(emptySet())

/** Whether the open [budgetId] was replaced on the server while edits here still wait, so its copy must stay. */
internal fun TandemMobileSession.mustKeepCopyOf(budgetId: String): Boolean =
    budgetId in replacedBudgets && pendingWrites.any { it.budgetId == budgetId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }

/**
 * [downloadBudgetAgain], unless the server no longer has [budgetId] while edits here still wait: they have no new copy to
 * go to, so this one stays as it is.
 */
internal suspend fun TandemMobileSession.downloadBudgetAgainOrKeepChanges(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String?,
    leaveUnsent: Boolean = false,
): Int? {
    // A new copy of a replaced budget gets another id, so this one stays while it holds changes or plans.
    if (confirmReplaced(budgetId)) {
        budgetQueue.holdLostInPlace(budgetId, replayPassword(budgetId, password))
        val kept = unsentChangeCount(budgetId)
        if (kept > 0 || hasVaultPlanning(budgetId)) return kept
    }
    val replayed = downloadBudgetAgain(budgetId, vault, password, leaveUnsent)
    if (replayed == null) syncPresentation = syncPresentation.copy(budgetId = budgetId)
    return replayed
}

/** Asks the server for its budgets again, then whether [budgetId] is still missing from them. */
private suspend fun TandemMobileSession.confirmReplaced(budgetId: String): Boolean {
    if (isAuthenticated) loadBudgets()
    return budgetId in replacedBudgets
}

/** Notes [budgetId] when a sync failed with [error] because the server no longer has it. */
internal fun ReplacedBudgets.reportSyncFailure(
    budgetId: String,
    error: Exception,
) {
    val errorCode =
        when (error) {
            is BudgetSyncRemoteException -> error.errorCode
            is TandemApiException -> error.errorCode
            else -> null
        }
    report(budgetId, errorCode)
}

/** Failures that mean the server no longer has the budget, or no longer lets this sign-in open it. */
internal val REPLACED_BUDGET_ERROR_CODES = setOf(BUDGET_UNAVAILABLE_ERROR_CODE, FILE_HAS_RESET_ERROR_CODE, FILE_NEEDS_UPLOAD_ERROR_CODE)
