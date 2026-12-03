package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetAccountLedger
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.ui.core.format.formatInteger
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
    if (budgetId.isBlank() || !host.apiClient.isAuthenticated) throw TandemApiException("sign_in_required")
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
    if (transactions.isEmpty() || transactions.size > 1_000) {
        host.feedback.budgetActionMessage = uiText(Res.string.session_statement_rows_range)
        return false
    }
    val payload =
        buildJsonObject {
            put("accountId", accountId)
            put("reviewed", true)
            put(
                "transactions",
                JsonArray(
                    transactions.map { transaction ->
                        buildJsonObject {
                            put("date", transaction.date)
                            put("amountMinor", transaction.amountMinor)
                            put("payeeName", transaction.payeeName)
                            transaction.notes?.let { put("notes", it) }
                            put("importedId", transaction.importedId)
                            transaction.matchId?.let { put("matchId", it) }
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
        "${formatInteger(transactions.size)} ${if (transactions.size == 1) "transaction" else "transactions"}",
    )
}

/** Transaction changes this device made in the last 90 days, newest first, including ones already sent. */
internal suspend fun BudgetEdits.deviceWriteHistory(budgetId: String): List<OutboxOperationEntity> =
    host.repository
        ?.budgetWrites(budgetId)
        ?.filter { it.recordType == "transaction" }
        ?.sortedByDescending { it.updatedAtEpochMs }
        .orEmpty()
