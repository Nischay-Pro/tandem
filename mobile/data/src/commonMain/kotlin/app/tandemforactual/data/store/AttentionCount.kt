package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** The preference that holds an account's settled imports while it reviews them first, or "off". */
fun importReviewKey(
    budgetId: String,
    accountId: String,
): String = "internal:import-review:$budgetId:$accountId"

const val IMPORT_REVIEW_OFF = "off"

/**
 * How many transactions want a person's attention: on-budget ones without a category, and imports still waiting for
 * approval in accounts that review them first. A transaction that is both counts once.
 */
suspend fun attentionCount(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    budgetId: String,
): Int {
    val offBudget =
        repository
            .findRecords(budgetId, "account")
            .filter { account -> (account.body()?.get("offbudget") as? JsonPrimitive)?.booleanOrNull == true }
            .mapTo(HashSet()) { it.recordId }
    val live = repository.findRecords(budgetId, "transaction").filterNot { it.localDeleted || it.remoteDeleted }
    val uncategorized =
        live.filter { it.categoryId == null && !it.isParent && it.transfer != true && it.accountId !in offBudget }
    val prefix = importReviewKey(budgetId, "")
    val waiting =
        preferences
            .filter { (key, value) -> key.startsWith(prefix) && value != IMPORT_REVIEW_OFF }
            .flatMap { (key, settled) ->
                val account = key.removePrefix(prefix)
                val done = settled.split(',').toSet()
                live.filter { tx ->
                    tx.accountId == account && tx.recordId !in done &&
                        (tx.body()?.get("importedId") as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true
                }
            }
    return (uncategorized + waiting).mapTo(HashSet()) { it.recordId }.size
}
