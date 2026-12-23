package app.tandemforactual.data.queued

import app.tandemforactual.data.calendar.CivilCalendar
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What waiting transaction changes add to each category's activity once Actual has them, by month and then category.
 * The month walk reads it as part of each month's spending, so balances, rollover, overspending and To Budget follow.
 */
data class WaitingActivity(
    val months: Map<String, Map<String, Long>> = emptyMap(),
) {
    fun isEmpty(): Boolean = months.isEmpty()

    fun of(monthId: String): Map<String, Long> = months[monthId].orEmpty()

    /** Whether any of it falls in [monthId] or a month before, the months whose figures it changes. */
    fun reaches(monthId: String): Boolean = months.keys.any { it <= monthId }

    /** The earliest month before [monthId] it changes, where a walk to [monthId] has to start. */
    fun startBefore(monthId: String): String? = months.keys.filter { it < monthId }.minOrNull()

    operator fun plus(other: WaitingActivity): WaitingActivity =
        when {
            other.isEmpty() -> this
            isEmpty() -> other
            else -> WaitingActivity(sum(listOf(this, other)))
        }
}

/** All of [this] added together. */
fun Iterable<WaitingActivity>.total(): WaitingActivity = WaitingActivity(sum(this))

private fun sum(all: Iterable<WaitingActivity>): Map<String, Map<String, Long>> {
    val total = mutableMapOf<String, MutableMap<String, Long>>()
    all.forEach { activity ->
        activity.months.forEach { (month, categories) ->
            val sums = total.getOrPut(month) { mutableMapOf() }
            categories.forEach { (category, amount) -> sums[category] = (sums[category] ?: 0L) + amount }
        }
    }
    return total
        .mapValues { (_, categories) -> categories.filterValues { it != 0L } }
        .filterValues { it.isNotEmpty() }
}

/**
 * What a waiting change's transactions are read against: the accounts off budget, the account each transfer payee moves
 * money to, and the synced other side of each transfer, by id.
 */
class TransactionLookups(
    val offBudget: Set<String> = emptySet(),
    val transferAccounts: Map<String, String> = emptyMap(),
    val partners: Map<String, JsonObject> = emptyMap(),
)

/**
 * What changing a transaction from [before] to [after] does to category activity, as Actual's `sum-amount` cells count
 * it: on-budget accounts only, a split's lines rather than the split, and no category on a transfer whose two accounts
 * are both on budget. Either may be null, for a new or a deleted transaction. The transfer's other side moves with it:
 * Actual deletes it with the transaction, gives it the opposite amount, and clears its category once both sides are on
 * budget.
 */
fun transactionActivity(
    before: JsonObject?,
    after: JsonObject?,
    lookups: TransactionLookups,
): WaitingActivity {
    val total = mutableMapOf<String, MutableMap<String, Long>>()

    fun add(
        transaction: JsonObject?,
        sign: Long,
    ) = transaction?.countedLines(lookups)?.forEach { line ->
        val month = total.getOrPut(line.month) { mutableMapOf() }
        month[line.category] = (month[line.category] ?: 0L) + sign * line.amount
    }
    val partner = before?.transferId()?.let(lookups.partners::get)
    add(before, -1L)
    add(after, 1L)
    add(partner, -1L)
    add(partner?.let { after?.partnerAfter(it, lookups) }, 1L)
    return WaitingActivity(total.mapValues { it.value.filterValues { amount -> amount != 0L } }.filterValues { it.isNotEmpty() })
}

private class CountedLine(
    val month: String,
    val category: String,
    val amount: Long,
)

private fun JsonObject.countedLines(lookups: TransactionLookups): List<CountedLine> {
    if (text(ACCOUNT_FIELD).let { it == null || it in lookups.offBudget }) return emptyList()
    val month = text(DATE_FIELD)?.take(CivilCalendar.MONTH_TEXT_LENGTH) ?: return emptyList()
    val split = objects(SUBTRANSACTIONS_FIELD)
    val lines = split.ifEmpty { if (flag(IS_PARENT_FIELD) == true) emptyList() else listOf(this) }
    return lines.mapNotNull { line ->
        val payee = line.text(PAYEE_FIELD) ?: text(PAYEE_FIELD)
        val betweenBudgetAccounts = lookups.transferAccounts[payee]?.let { it !in lookups.offBudget } == true
        val category = line.text(CATEGORY_FIELD)?.takeUnless { betweenBudgetAccounts } ?: return@mapNotNull null
        line.long(AMOUNT_FIELD)?.let { CountedLine(month, category, it) }
    }
}

/**
 * The other side of this transfer once Actual applies the change, from [partner] as it is synced: in the account the
 * payee now moves money to, with the opposite amount, and no category when both accounts are on budget or both off. It
 * is gone once the payee no longer moves money to an account.
 */
private fun JsonObject.partnerAfter(
    partner: JsonObject,
    lookups: TransactionLookups,
): JsonObject? {
    val target = lookups.transferAccounts[text(PAYEE_FIELD)] ?: return null
    if (objects(SUBTRANSACTIONS_FIELD).isNotEmpty()) return null
    val amount = long(AMOUNT_FIELD) ?: return null
    val sameSide = (target in lookups.offBudget) == (text(ACCOUNT_FIELD) in lookups.offBudget)
    val category = partner[CATEGORY_FIELD]?.takeUnless { sameSide }
    return JsonObject(
        partner - CATEGORY_FIELD - SUBTRANSACTIONS_FIELD - PAYEE_FIELD +
            listOfNotNull(
                ACCOUNT_FIELD to JsonPrimitive(target),
                AMOUNT_FIELD to JsonPrimitive(-amount),
                category?.let { CATEGORY_FIELD to it },
            ),
    )
}

/** Whether this account record is off budget. */
internal fun JsonObject.isOffBudget(): Boolean = flag(OFFBUDGET_FIELD) == true || flag(OFF_BUDGET_FIELD) == true

/** The id of this transaction's other side, when it's a linked transfer. */
internal fun JsonObject.transferId(): String? = text(TRANSFER_ID_FIELD) ?: text(TRANSFER_ID_COLUMN)

/** The payees this transaction and its split lines name. */
internal fun JsonObject.payeeIds(): List<String> = (listOf(this) + objects(SUBTRANSACTIONS_FIELD)).mapNotNull { it.text(PAYEE_FIELD) }

/** The account this transaction is in. */
internal fun JsonObject.accountId(): String? = text(ACCOUNT_FIELD)
