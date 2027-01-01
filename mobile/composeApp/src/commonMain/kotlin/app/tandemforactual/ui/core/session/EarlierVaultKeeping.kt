package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.hasUnsentWrites
import app.tandemforactual.data.store.holdDoneWrites
import app.tandemforactual.ui.core.session.budget.lostWithCopy

/** Only entries kept [budgetId]'s vault: deletes it, unless one was sealed meanwhile. */
internal suspend fun deleteUnlessWaiting(
    vault: EncryptedBudgetVault,
    budgetId: String,
): Boolean {
    val inbox = vault.inboxFile(budgetId) ?: return false
    return SealedInbox(inbox, budgetId).waitingCount { vault.deleteCurrent(budgetId) } == 0
}

/**
 * Whether nothing in the vault of [budgetId], opened as [database], or in its copy still lacks Actual's confirmation.
 * What the copy lost is held for review, and a vault that has to stay is listed.
 */
internal suspend fun TandemMobileSession.holdsNothingElse(
    database: TandemDatabase,
    budgetId: String,
    password: String,
): Boolean {
    val rows = LocalBudgetRepository(database, writeLock = writeLock, now = nowEpochMillis)
    rows.holdDoneWrites(budgetId, 0L, lostWithCopy(budgetId, password))
    val nothing =
        !rows.hasUnsentWrites(budgetId) &&
            budgetId !in vaultsWithUnsentEdits() &&
            copyOnlyChanges(budgetId, password)?.count == 0
    if (!nothing) markVaultUnsentEdits(budgetId, unsent = true)
    return nothing
}
