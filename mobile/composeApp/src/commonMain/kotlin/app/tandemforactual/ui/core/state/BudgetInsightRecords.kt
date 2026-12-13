@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.observeActivitySearchRecords
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.reports_deleted_account
import app.tandemforactual.ui.generated.resources.reports_deleted_category
import app.tandemforactual.ui.generated.resources.reports_deleted_payee
import app.tandemforactual.ui.generated.resources.reports_no_account
import org.jetbrains.compose.resources.stringResource

/** The open budget's transactions as stored on the device, or null until they've loaded. */
@Composable
internal fun rememberBudgetTransactions(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<SearchableBudgetTransaction>? {
    val budgetId = state.selectedBudgetId
    LaunchedEffect(budgetId, mobileSession.databaseGeneration) {
        if (budgetId.isNotBlank()) mobileSession.observeActivitySearchRecords(budgetId)
    }
    return mobileSession.activitySearchRecords.takeIf { mobileSession.activitySearchRecordsBudgetId == budgetId && budgetId.isNotBlank() }
}

/** Ids of categories that hold income, either flagged themselves or sitting in an income group. */
internal fun TandemMobileSession.incomeCategoryIds(): Set<String> {
    val incomeGroups =
        categoryGroupRecords
            .filter { it.recordBody()?.booleanValue(IS_INCOME_COLUMN) == true }
            .mapTo(mutableSetOf()) { it.recordId }
    return categoryRecords
        .filter { record ->
            val body = record.recordBody()
            body?.booleanValue(IS_INCOME_COLUMN) == true ||
                (body?.stringValue(GROUP_FIELD) ?: body?.stringValue(CAT_GROUP_COLUMN) ?: body?.stringValue(GROUP_ID_COLUMN)) in
                incomeGroups
        }.mapTo(mutableSetOf()) { it.recordId }
}

/** Ids of the accounts kept off budget, whose money the budget and its reports leave out. */
internal fun TandemMobileSession.offBudgetAccountIds(): Set<String> =
    accountRecords.filter { it.recordBody().isOffBudgetAccount() }.mapTo(mutableSetOf()) { it.recordId }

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

/**
 * Money in for the selected month: income categories without starting balances, plus deposits that aren't categorized yet,
 * and the month's transactions used for counts.
 */
internal fun monthMoneyIn(
    state: AppState,
    month: LiveBudgetMonthSummary?,
    transactions: List<TransactionItem>,
): Pair<Long, List<TransactionItem>> {
    val incomeCategories =
        month
            ?.groups
            .orEmpty()
            .filter { it.isIncome }
            .flatMap { it.categories }
    val startingBalances = incomeCategories.filter { isStartingBalancesCategory(it.name) }.map { it.id }.toSet()
    val monthTransactions =
        transactions.filter {
            it.dateIso.startsWith(state.selectedMonthId) &&
                !it.isTransfer &&
                !it.isSplitParent &&
                it.categoryId !in startingBalances &&
                !isStartingBalancePayee(it.payee)
        }
    val income =
        incomeCategories.filterNot { it.id in startingBalances }.sumOf { it.activityMinor } +
            monthTransactions.filter { it.amountMinorUnits > 0 && it.categoryId.isNullOrBlank() }.sumOf { it.amountMinorUnits }
    return income to monthTransactions
}

/** The selected month's on-budget transactions from the whole local history, not just the latest page. */
@Composable
internal fun rememberMonthTransactions(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<TransactionItem> {
    val records = rememberBudgetTransactions(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val accountRecords = mobileSession.accountRecords
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    return remember(records, names, accountRecords, state.selectedMonthId, todayIso, dateLabels) {
        val offBudget = mobileSession.offBudgetAccountIds()
        monthTransactionItems(records.orEmpty(), state.selectedMonthId, names, offBudget, todayIso, dateLabels)
    }
}

internal fun monthTransactionItems(
    records: List<SearchableBudgetTransaction>,
    monthId: String,
    names: RecordNames,
    offBudgetAccountIds: Set<String>,
    todayIso: String = platformTodayIsoDate(),
    dateLabels: TransactionDateLabels = ENGLISH_TRANSACTION_DATE_LABELS,
): List<TransactionItem> =
    records
        .filter { !it.isParent && it.accountId !in offBudgetAccountIds && it.recordDate.orEmpty().startsWith(monthId) }
        .mapNotNull { record ->
            val amount = record.amountMinor ?: return@mapNotNull null
            val payee = record.payeeId?.let(names.payees::get) ?: record.payeeId ?: names.fallbacks.noPayee
            TransactionItem(
                payee = payee,
                category = names.category(record.categoryId),
                dateLabel = formatTransactionListDate(record.recordDate, todayIso, dateLabels),
                amountMinorUnits = amount,
                icon = payee.take(1).uppercase(),
                account = record.accountId?.let(names.accounts::get) ?: record.accountId ?: names.fallbacks.noAccount,
                accountId = record.accountId,
                recordId = record.recordId,
                dateIso = record.recordDate.orEmpty(),
                payeeId = record.payeeId,
                categoryId = record.categoryId,
                isTransfer = record.transfer == true,
            )
        }
