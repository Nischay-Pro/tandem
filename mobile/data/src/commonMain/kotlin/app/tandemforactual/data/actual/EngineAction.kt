package app.tandemforactual.data.actual

import kotlin.math.abs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val PERCENT = 100.0
private const val PERCENT_TOLERANCE = 1e-9
private const val UNSUPPORTED = "A rule uses a formula or template. Make this change in Actual."

internal class EngineAction(
    val op: String,
    private val field: String?,
    private val value: Any?,
    private val options: JsonObject?,
) {
    val splitIndex: Int get() = (options?.get("splitIndex") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
    val method: String? get() = (options?.get("method") as? JsonPrimitive)?.contentOrNull

    val percent: Double get() = (value as Number).toDouble()

    fun percentOf(amount: Long): Long = jsMathRound(amount * (percent / PERCENT)).toLong()

    fun applyTo(transaction: MutableMap<String, Any?>) {
        if (options?.get("formula") != null || options?.get("template") != null) throw UnsupportedRuleException(UNSUPPORTED)
        when (op) {
            "set" -> {
                transaction[field!!] = value
                if (field == "payee_name") transaction["payee"] = "new"
            }

            "set-split-amount" -> {
                when (method) {
                    "fixed-amount" -> transaction["amount"] = (value as Number).toLong()
                    "formula" -> throw UnsupportedRuleException(UNSUPPORTED)
                }
            }

            "link-schedule" -> {
                transaction["schedule"] = value
            }

            "prepend-notes", "append-notes" -> {
                transaction["notes"] = notes(transaction["notes"] as String?)
            }

            "delete-transaction" -> {
                transaction["tombstone"] = 1L
            }
        }
    }

    private fun notes(current: String?): Any? =
        when {
            current.isNullOrEmpty() -> value
            op == "prepend-notes" -> "$value$current"
            else -> "$current$value"
        }
}

internal fun applyActions(
    actions: List<EngineAction>,
    transaction: Map<String, Any?>,
    percentSplitsAddUp: Boolean,
    newId: () -> String,
): Map<String, Any?> {
    val result = LinkedHashMap(transaction)
    actions.filter { it.splitIndex == 0 }.forEach { it.applyTo(result) }
    if ((actions.maxOfOrNull { it.splitIndex } ?: 0) <= 0 || truthy(result["is_child"])) return result
    return split(actions.filter { it.splitIndex != 0 }, result, percentSplitsAddUp, newId)
}

private fun child(
    parent: Map<String, Any?>,
    sortOrder: Any?,
    newId: () -> String,
    payee: Any? = parent["payee"],
): MutableMap<String, Any?> =
    linkedMapOf(
        "amount" to 0L,
        "category" to parent["category"],
        "payee" to payee,
        "id" to newId(),
        "account" to parent["account"],
        "date" to parent["date"],
        "cleared" to parent["cleared"],
        "reconciled" to parent["reconciled"],
        "starting_balance_flag" to parent["starting_balance_flag"],
        "sort_order" to sortOrder,
        "is_child" to true,
        "parent_id" to parent["id"],
        "error" to null,
    )

private fun amountOf(row: Map<String, Any?>): Long = (row["amount"] as Number?)?.toLong() ?: 0L

private fun remainder(list: List<Map<String, Any?>>): Long = amountOf(list[0]) - list.drop(1).sumOf(::amountOf)

private fun split(
    actions: List<EngineAction>,
    transaction: Map<String, Any?>,
    percentSplitsAddUp: Boolean,
    newId: () -> String,
): Map<String, Any?> {
    val amount = amountOf(transaction)
    val parent = LinkedHashMap(transaction - "subtransactions")
    val first = child(parent, null, newId).also { if (truthy(it["sort_order"]).not()) it["sort_order"] = -1L }
    parent["is_parent"] = true
    parent["payee"] = null
    val list = mutableListOf<MutableMap<String, Any?>>(parent, first)
    for (action in actions) {
        val index = action.splitIndex + 1
        while (index >= list.size) {
            val previous = list.last()
            list += child(parent, ((previous["sort_order"] as Number?)?.toLong() ?: 0L) - 1, newId, previous["payee"] ?: parent["payee"])
        }
        action.applyTo(list[index])
    }
    shareSplitAmounts(actions, list, percentSplitsAddUp)
    list.removeAt(1)
    val subtransactions = list.drop(1)
    val total = subtransactions.sumOf(::amountOf)
    return LinkedHashMap(list[0]).apply {
        this["subtransactions"] = subtransactions
        this["error"] =
            if (total == amount) null else mapOf("type" to "SplitTransactionError", "version" to 1L, "difference" to amount - total)
    }
}

/** Fixed-percent splits take their share of what fixed amounts left, then remainder splits share the rest evenly. */
private fun shareSplitAmounts(
    actions: List<EngineAction>,
    list: List<MutableMap<String, Any?>>,
    percentSplitsAddUp: Boolean,
) {
    val afterFixed = remainder(list)
    val percents = actions.filter { it.op == "set-split-amount" && it.method == "fixed-percent" }
    val remainders = actions.filter { it.op == "set-split-amount" && it.method == "remainder" }
    if (percentSplitsAddUp && remainders.isEmpty() && coverEverything(percents)) {
        shareRunningTotal(percents, list, afterFixed)
    } else {
        percents.forEach { list[it.splitIndex + 1]["amount"] = it.percentOf(afterFixed) }
    }
    if (remainders.isEmpty()) return
    val each = jsMathRound(remainder(list).toDouble() / remainders.size).toLong()
    remainders.forEach { list[it.splitIndex + 1]["amount"] = each }
    val last = remainders.maxOf { it.splitIndex + 1 }
    list[last]["amount"] = (list[last]["amount"] as Long) + remainder(list)
}

/** Whether the percentages make 100 and each goes to its own split. */
private fun coverEverything(percents: List<EngineAction>): Boolean =
    percents.distinctBy { it.splitIndex }.size == percents.size && abs(percents.sumOf { it.percent } - PERCENT) < PERCENT_TOLERANCE

/** Rounds the running total instead of each share, so the shares add up to [amount]. */
private fun shareRunningTotal(
    percents: List<EngineAction>,
    list: List<MutableMap<String, Any?>>,
    amount: Long,
) {
    var percent = 0.0
    var given = 0L
    percents.forEachIndexed { index, action ->
        percent += action.percent
        val upTo = if (index == percents.lastIndex) amount else jsMathRound(amount * percent / PERCENT).toLong()
        list[action.splitIndex + 1]["amount"] = upTo - given
        given = upTo
    }
}
