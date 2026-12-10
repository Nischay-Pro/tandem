package app.tandemforactual.data.store

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * How many transactions want a person's attention: on-budget ones without a category, and those whose notes carry
 * Actual's `#unreviewed` tag, waiting under To approve. A transaction that is both counts once.
 */
suspend fun attentionCount(
    repository: LocalBudgetRepository,
    budgetId: String,
): Int {
    val offBudget =
        repository
            .findRecords(budgetId, "account")
            .filter { account -> (account.body()?.get("offbudget") as? JsonPrimitive)?.booleanOrNull == true }
            .map { it.recordId }
    val uncategorized = repository.database.budgetRecordDao().findUncategorizedTransactionIds(budgetId, offBudget)
    return (uncategorized + repository.observeUnreviewedTransactionIds(budgetId, accountId = null).first()).toSet().size
}
