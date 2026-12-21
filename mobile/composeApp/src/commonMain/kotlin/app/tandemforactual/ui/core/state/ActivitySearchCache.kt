package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.search.ActivitySearchRecord

/**
 * What search indexes: the budget's transactions and records, its display settings, how it counts income and spending,
 * and where queued deletes send deleted categories' transactions.
 */
internal data class ActivitySearchSources(
    val transactions: List<SearchableBudgetTransaction>,
    val accounts: List<BudgetRecordEntity>,
    val payees: List<BudgetRecordEntity>,
    val categories: List<BudgetRecordEntity>,
    val categoryGroups: List<BudgetRecordEntity>,
    val displaySettings: BudgetDisplaySettings?,
    val countingOptions: CountingOptions,
    val categoryTransfers: Map<String, String> = emptyMap(),
) {
    /** Whether [other] holds these very lists and equal settings, without comparing every record. */
    fun sameAs(other: ActivitySearchSources): Boolean =
        transactions === other.transactions &&
            accounts === other.accounts &&
            payees === other.payees &&
            categories === other.categories &&
            categoryGroups === other.categoryGroups &&
            displaySettings == other.displaySettings &&
            countingOptions == other.countingOptions &&
            categoryTransfers == other.categoryTransfers
}

/** Only the switches that change what search counts as income or spending, so the net-worth ones never rebuild the index. */
internal fun CountingOptions.forSearch(): CountingOptions =
    CountingOptions(offBudgetTransfersAsSpending = offBudgetTransfersAsSpending, hiddenCategoriesInSpending = hiddenCategoriesInSpending)

internal data class ActivitySearchCache(
    val budgetId: String,
    val sources: ActivitySearchSources,
    val searchableRecords: List<ActivitySearchRecord>,
) {
    fun matches(
        budgetId: String,
        sources: ActivitySearchSources,
    ): Boolean = this.budgetId == budgetId && this.sources.sameAs(sources)
}
