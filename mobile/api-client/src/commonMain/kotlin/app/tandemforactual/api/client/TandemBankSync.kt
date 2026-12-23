package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ImportRow
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.reasonFor

/** Minutes between automatic bank syncs, as Actual's Automatic syncing setting stores them; 0 is off. */
suspend fun TandemApiClient.budgetBankSyncInterval(
    budgetId: String,
    encryptionPassword: String?,
): Int = call { budget(budgetId, encryptionPassword).bankSyncInterval(today()) }

suspend fun TandemApiClient.setBudgetBankSyncInterval(
    budgetId: String,
    minutes: Int,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setBankSyncInterval(minutes) }

/** Actual's `reviewNewTransactions` flag: whether bank sync tags each transaction it adds with `#unreviewed`. */
suspend fun TandemApiClient.budgetReviewsNewBankTransactions(
    budgetId: String,
    encryptionPassword: String?,
): Boolean = call { budget(budgetId, encryptionPassword).reviewsNewBankTransactions(today()) }

suspend fun TandemApiClient.setBudgetReviewsNewBankTransactions(
    budgetId: String,
    on: Boolean,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.setReviewNewBankTransactions(on) }

suspend fun TandemApiClient.automaticBankSyncDue(
    budgetId: String,
    encryptionPassword: String?,
    now: Long,
    lastAutomaticRun: Long?,
): Boolean = call { budget(budgetId, encryptionPassword).automaticBankSyncDue(today(), now, lastAutomaticRun) }

/**
 * Whether Actual's Automatic syncing says a bank sync is due, from the open app or a background task. A due attempt is
 * recorded before the caller syncs, so a bank that keeps failing waits a full interval wherever the next check runs.
 */
suspend fun TandemApiClient.claimDueBankSync(
    budgetId: String,
    encryptionPassword: String?,
    preferences: AppPreferencesStore,
    now: Long,
): Boolean {
    val key = "$LAST_AUTOMATIC_BANK_SYNC_KEY:$budgetId"
    val due =
        writeLock.reasonFor(budgetId) == null &&
            automaticBankSyncDue(budgetId, encryptionPassword, now, preferences.read()[key]?.toLongOrNull())
    if (due) preferences.putValue(key, now.toString())
    return due
}

private const val LAST_AUTOMATIC_BANK_SYNC_KEY = "internal:bank-sync-last-automatic-run"

/** Runs bank sync for every linked account, reversing each amount for the [flippedAccounts] saved in planning records. */
@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.runBudgetBankSync(
    budgetId: String,
    encryptionPassword: String?,
    flippedAccounts: Set<String> = emptySet(),
): Unit = call { budget(budgetId, encryptionPassword).bankSync(today(), flippedAccounts) }

suspend fun TandemApiClient.importBudgetAccountTransactions(
    budgetId: String,
    accountId: String,
    transactions: List<StatementImportItem>,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
    reviewed: Boolean = false,
): StatementImportSummary =
    edit(budgetId, encryptionPassword, imported(idempotencyKeyOverride)) { edits ->
        val result =
            edits.importTransactions(
                accountId,
                transactions.map {
                    ImportRow(
                        it.date,
                        it.amountMinor,
                        it.payeeName,
                        it.notes,
                        it.importedId,
                        cleared = true.takeIf { reviewed },
                        matchId = it.matchId,
                        fileAmount = it.fileAmountMinor,
                    )
                },
                reviewed,
            )
        StatementImportSummary(result.added.size, result.updated.size, 0)
    }

/** The account's transactions between two dates, read from this device's copy of the budget, for statement matching. */
suspend fun TandemApiClient.budgetAccountLedger(
    budgetId: String,
    accountId: String,
    from: String,
    to: String,
    encryptionPassword: String?,
): List<StatementLedgerTransaction> =
    call {
        budget(budgetId, encryptionPassword).ledger(accountId, from, to).map {
            StatementLedgerTransaction(
                it.id,
                it.date,
                it.amount,
                it.payeeName,
                it.importedPayee,
                it.notes,
                it.importedId,
                it.cleared,
                it.reconciled,
                it.bankSynced,
                it.fileDate,
                it.fileAmount,
                it.filePayee,
            )
        }
    }

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.previewBudgetAccountStatementImport(
    budgetId: String,
    accountId: String,
    importedIds: List<String>,
    encryptionPassword: String?,
): StatementImportPreview = StatementImportPreview(call { budget(budgetId, encryptionPassword).importedIds(accountId, importedIds) })
