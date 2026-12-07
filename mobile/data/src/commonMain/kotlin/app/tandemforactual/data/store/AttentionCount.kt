package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** The preference that holds an account's settled imports while it reviews them first, or "off". */
fun importReviewKey(
    budgetId: String,
    accountId: String,
): String = "internal:import-review:$budgetId:$accountId"

const val IMPORT_REVIEW_OFF = "off"

/** The preference that holds the transactions automation apps added for review, waiting to be approved. */
fun automationReviewKey(budgetId: String): String = "internal:automation-review:$budgetId"

/** Transaction ids stored under [automationReviewKey]. */
fun decodeHeldTransactions(stored: String?): Set<String> =
    stored
        ?.split(',')
        ?.filter { it.isNotBlank() }
        ?.toSet()
        .orEmpty()

fun encodeHeldTransactions(ids: Set<String>): String = ids.sorted().joinToString(",")

/**
 * How many transactions want a person's attention: on-budget ones without a category, imports still waiting for
 * approval in accounts that review them first, and automation adds held for review. A transaction that is both counts once.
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
    val dao = repository.database.budgetRecordDao()
    val uncategorized = dao.findUncategorizedTransactionIds(budgetId, offBudget.toList())
    val prefix = importReviewKey(budgetId, "")
    val waiting =
        preferences
            .filter { (key, value) -> key.startsWith(prefix) && value != IMPORT_REVIEW_OFF }
            .flatMap { (key, settled) ->
                val account = key.removePrefix(prefix)
                val done = settled.split(',').toSet()
                repository.findRecords(budgetId, "transaction", accountId = account).filter { tx ->
                    tx.live && tx.recordId !in done &&
                        (tx.body()?.get("importedId") as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true
                }
            }.map { it.recordId }
    val held =
        decodeHeldTransactions(preferences[automationReviewKey(budgetId)])
            .chunked(400)
            .flatMap { dao.findVisibleByIds(budgetId, "transaction", it) }
            .filter { it.live }
            .map { it.recordId }
    return (uncategorized + waiting + held).toSet().size
}

private val BudgetRecordEntity.live: Boolean get() = !localDeleted && !remoteDeleted
