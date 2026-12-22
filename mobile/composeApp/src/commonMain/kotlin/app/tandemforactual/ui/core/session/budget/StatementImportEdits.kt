package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetAccountLedger
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FILE_AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.MATCH_ID_FIELD
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_ROWS
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.core.REVIEWED_FIELD
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_statement_rows_range
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The account's transactions around the statement's dates, from this device's copy of the budget. */
internal suspend fun BudgetEdits.statementLedger(
    budgetId: String,
    accountId: String,
    from: String,
    to: String,
    encryptionPassword: String?,
): List<StatementLedgerTransaction> {
    if (budgetId.isBlank() || !host.apiClient.isAuthenticated) throw TandemApiException(SIGN_IN_REQUIRED_ERROR_CODE)
    return host.apiClient.withExclusiveSession {
        host.apiClient.budgetAccountLedger(budgetId, accountId, from, to, encryptionPassword)
    }
}

internal suspend fun BudgetEdits.importStatementTransactions(
    budgetId: String,
    accountId: String,
    transactions: List<StatementImportItem>,
    encryptionPassword: String?,
): Boolean {
    if (transactions.isEmpty() || transactions.size > MAX_STATEMENT_IMPORT_ROWS) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_statement_rows_range)
        return false
    }
    val payload =
        buildJsonObject {
            put(ACCOUNT_ID_FIELD, accountId)
            put(REVIEWED_FIELD, true)
            put(
                TRANSACTIONS_FIELD,
                JsonArray(
                    transactions.map { transaction ->
                        buildJsonObject {
                            put(DATE_FIELD, transaction.date)
                            put(AMOUNT_MINOR_FIELD, transaction.amountMinor)
                            put(FILE_AMOUNT_MINOR_FIELD, transaction.fileAmountMinor)
                            put(PAYEE_NAME_FIELD, transaction.payeeName)
                            transaction.notes?.let { put(NOTES_FIELD, it) }
                            transaction.importedId?.let { put(IMPORTED_ID_FIELD, it) }
                            transaction.matchId?.let { put(MATCH_ID_FIELD, it) }
                        }
                    },
                ),
            )
        }
    return queue.enqueueOfflineBudgetMutation(
        budgetId,
        BudgetReorderKind.IMPORT_STATEMENT,
        "statement-${Uuid.random()}",
        "imports",
        payload,
        encryptionPassword,
    )
}

/** Transaction changes this device made in the last 90 days, newest first, including ones already sent. */
internal suspend fun BudgetEdits.deviceWriteHistory(budgetId: String): List<OutboxOperationEntity> =
    host.repository
        ?.budgetWrites(budgetId)
        ?.filter { it.recordType == TRANSACTION_RECORD }
        ?.sortedByDescending { it.updatedAtEpochMs }
        .orEmpty()
