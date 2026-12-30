@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.observeActivitySearchRecords
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.reports_deleted_account
import app.tandemforactual.ui.generated.resources.reports_deleted_category
import app.tandemforactual.ui.generated.resources.reports_deleted_payee
import app.tandemforactual.ui.generated.resources.reports_no_account
import org.jetbrains.compose.resources.stringResource

/**
 * The open budget's transactions as stored on the device, or null until they've loaded. Rows in a category whose delete
 * waits to sync are in its transfer category, as Actual's category mapping will put them.
 */
@Composable
internal fun rememberBudgetTransactions(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<SearchableBudgetTransaction>? {
    val budgetId = state.selectedBudgetId
    LaunchedEffect(budgetId, mobileSession.databaseGeneration) {
        if (budgetId.isNotBlank()) mobileSession.observeActivitySearchRecords(budgetId)
    }
    val deletes = rememberWaitingDeletes(budgetId, mobileSession)
    val rows =
        mobileSession.activitySearchRecords.takeIf {
            mobileSession.activitySearchRecordsBudgetId == budgetId && budgetId.isNotBlank()
        }
    return remember(rows, deletes) { rows?.let(deletes::rows) }
}

@Composable
internal fun TandemMobileSession.rememberRecordNames(): RecordNames {
    val fallbacks = recordNameFallbacks()
    return remember(categoryRecords, payeeRecords, accountRecords, fallbacks) {
        RecordNames(
            categoryRecords.mapNotNull { r -> r.recordName()?.let { r.recordId to it } }.toMap(),
            payeeRecords.mapNotNull { r -> r.recordName()?.let { r.recordId to it } }.toMap(),
            accountRecords.mapNotNull { r -> r.recordName()?.let { r.recordId to it } }.toMap(),
            fallbacks,
        )
    }
}

/** What to show for a record that is missing, or was deleted since a transaction pointed at it. */
internal data class RecordNameFallbacks(
    val uncategorized: String,
    val deletedCategory: String,
    val noPayee: String,
    val deletedPayee: String,
    val noAccount: String,
    val deletedAccount: String,
)

@Composable
internal fun recordNameFallbacks(): RecordNameFallbacks =
    RecordNameFallbacks(
        uncategorized = stringResource(Res.string.accounts_uncategorized),
        deletedCategory = stringResource(Res.string.reports_deleted_category),
        noPayee = stringResource(Res.string.accounts_no_payee),
        deletedPayee = stringResource(Res.string.reports_deleted_payee),
        noAccount = stringResource(Res.string.reports_no_account),
        deletedAccount = stringResource(Res.string.reports_deleted_account),
    )

internal data class RecordNames(
    val categories: Map<String, String>,
    val payees: Map<String, String>,
    val accounts: Map<String, String>,
    val fallbacks: RecordNameFallbacks,
) {
    fun category(id: String?): String =
        id?.takeIf { it.isNotEmpty() }?.let { categories[it] ?: fallbacks.deletedCategory } ?: fallbacks.uncategorized
}

/** [RecordNames.category] as a page shows it: a real name is masked while names are hidden. */
@Composable
@ReadOnlyComposable
internal fun RecordNames.shownCategory(id: String?): String = categories[id]?.let { maskedName(it) } ?: category(id)

/** [records] as transaction list rows, named from [names] and dated relative to [todayIso]. */
internal fun transactionListItems(
    records: List<SearchableBudgetTransaction>,
    names: RecordNames,
    todayIso: String,
    dateLabels: TransactionDateLabels,
): List<TransactionItem> =
    records
        .mapNotNull { record ->
            val amount = record.amountMinor ?: return@mapNotNull null
            val payee = record.payeeId?.let { names.payees[it] ?: names.fallbacks.deletedPayee } ?: names.fallbacks.noPayee
            TransactionItem(
                payee = payee,
                category = names.category(record.categoryId),
                dateLabel = formatTransactionListDate(record.recordDate, todayIso, dateLabels),
                amountMinorUnits = amount,
                icon = payee.take(1).uppercase(),
                account = record.accountId?.let { names.accounts[it] ?: names.fallbacks.deletedAccount } ?: names.fallbacks.noAccount,
                accountId = record.accountId,
                recordId = record.recordId,
                dateIso = record.recordDate.orEmpty(),
                payeeId = record.payeeId,
                categoryId = record.categoryId,
                isTransfer = record.transfer == true,
            )
        }
