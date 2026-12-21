package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.monthIdOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

private val unsentStatuses = setOf(QUEUED_STATUS, SENDING_STATUS)

/** How each transaction edit not yet applied to the budget changes category activity in [monthId], by operation id. */
internal fun pendingTransactionActivity(
    writes: List<OutboxOperationEntity>,
    monthId: String,
    offBudgetAccountIds: Set<String>,
): Map<String, Map<String, Long>> =
    writes
        .filter { it.recordType == TRANSACTION_RECORD && it.status in unsentStatuses && it.serverOperationId == null }
        .associate { write ->
            val activity = mutableMapOf<String, Long>()
            val before = write.baseSnapshotJson.takeIf { write.action != LocalWriteAction.CREATE.name }?.let(::parseTransaction)
            val after = write.optimisticJson.takeIf { write.action != LocalWriteAction.DELETE.name }?.let(::parseTransaction)
            before?.categoryAmounts(monthId, offBudgetAccountIds)?.forEach { (category, amount) ->
                activity[category] = (activity[category] ?: 0L) - amount
            }
            after?.categoryAmounts(monthId, offBudgetAccountIds)?.forEach { (category, amount) ->
                activity[category] = (activity[category] ?: 0L) + amount
            }
            write.operationId to activity.filterValues { it != 0L }
        }.filterValues { it.isNotEmpty() }

private fun parseTransaction(json: String): JsonObject? = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull()

private fun JsonObject.categoryAmounts(
    monthId: String,
    offBudgetAccountIds: Set<String>,
): List<Pair<String, Long>> {
    if (stringValue(DATE_FIELD)?.let(::monthIdOf) != monthId || stringValue(ACCOUNT_FIELD) in offBudgetAccountIds) return emptyList()
    val lines = (this[SUBTRANSACTIONS_FIELD] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    return lines.ifEmpty { listOf(this) }.mapNotNull { line ->
        val category = line.stringValue(CATEGORY_FIELD) ?: return@mapNotNull null
        val amount = line.longValue(AMOUNT_FIELD) ?: return@mapNotNull null
        category to amount
    }
}

/**
 * The activity to lay over the synced month. An edit that has just been sent keeps its activity until the month
 * recomputed with it arrives, so the figures don't step back while the sync finishes.
 */
internal class PendingActivityOverlay {
    private var unsent = emptyMap<String, Map<String, Long>>()
    private var held = emptyMap<String, Map<String, Long>>()
    private var monthKey: String? = null

    fun update(
        activity: Map<String, Map<String, Long>>,
        remainingOperationIds: Set<String>,
        month: String?,
    ): Map<String, Long> {
        val monthChanged = month != monthKey
        held =
            if (monthChanged) {
                emptyMap()
            } else {
                held + unsent.filterKeys { it !in activity && it !in remainingOperationIds }
            }
        unsent = activity
        monthKey = month
        val total = mutableMapOf<String, Long>()
        (unsent.values + held.values).forEach { changes ->
            changes.forEach { (category, amount) -> total[category] = (total[category] ?: 0L) + amount }
        }
        return total.filterValues { it != 0L }
    }
}

/**
 * The month with [activity] added to its categories, as Actual will count it once the edits sync. Activity in a deleted
 * category counts in its transfer category.
 */
internal fun LiveBudgetMonthSummary.withPendingActivity(activity: Map<String, Long>): LiveBudgetMonthSummary {
    if (activity.isEmpty()) return this
    val moved = activity.entries.groupBy({ categoryTransfers[it.key] ?: it.key }, { it.value }).mapValues { it.value.sum() }
    var spent = 0L
    var income = 0L
    val adjusted =
        groups.map { group ->
            group.copy(
                categories =
                    group.categories.map { category ->
                        val change = moved[category.id] ?: return@map category
                        if (group.isIncome) income += change else spent += change
                        category.copy(
                            activityMinor = category.activityMinor + change,
                            balanceMinor = category.balanceMinor + change,
                            pendingChanges = true,
                        )
                    },
            )
        }
    return copy(
        groups = adjusted,
        toBudgetMinor = toBudgetMinor?.plus(income),
        incomeAvailableMinor = incomeAvailableMinor?.plus(income),
        totalIncomeMinor = totalIncomeMinor?.plus(income),
        totalSpentMinor = totalSpentMinor?.plus(spent),
        totalBalanceMinor = totalBalanceMinor?.plus(spent),
    )
}
