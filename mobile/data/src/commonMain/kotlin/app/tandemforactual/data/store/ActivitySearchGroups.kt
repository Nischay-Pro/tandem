package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The place of [amount] among these rising amounts, or the place it would take. */
private fun LongArray.placeOf(amount: Long): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) / 2
        if (this[middle] < amount) low = middle + 1 else high = middle
    }
    return low
}

/** The amounts of an order by size: each size without its sign, largest or smallest first, read from the amount index. */
suspend fun LocalBudgetRepository.amountScanOrder(
    budgetId: String,
    largestFirst: Boolean,
): ActivityScanOrder {
    val sizes =
        (database.budgetRecordDao().findAmounts(budgetId).map { abs(it) } + 0L)
            .distinct()
            .sorted()
            .toLongArray()

    fun indexOf(size: Long): Int {
        val ascending = sizes.placeOf(size)
        return if (largestFirst) sizes.size - 1 - ascending else ascending
    }
    return ActivityScanOrder(
        key = if (largestFirst) AMOUNT_HIGH_TO_LOW else AMOUNT_LOW_TO_HIGH,
        groupCount = sizes.size,
        groupOf = { indexOf(abs(it.amountMinor ?: 0L)) },
        group = { index ->
            val at = if (largestFirst) sizes.size - 1 - index else index
            ActivityScanGroup(listOf(ActivityScanFilter.AbsAmount(sizes[at])))
        },
    )
}

/**
 * The payees of an order by name, ignoring case, with the payees that share a name read as one group, rows with no
 * payee under [noPayee] and rows of a payee that is not in [names] under [deletedPayee].
 */
fun payeeScanOrder(
    names: Map<String, String>,
    noPayee: String,
    deletedPayee: String,
): ActivityScanOrder {
    val named = names.entries.map { it.value to ActivityScanFilter.Payees(setOf(it.key)) }
    val labelled = named + (noPayee to ActivityScanFilter.NoPayee) + (deletedPayee to ActivityScanFilter.UnknownPayee(names.keys))
    val groups = mutableListOf<MutableList<ActivityScanFilter>>()
    var last: String? = null
    for ((name, filter) in labelled.sortedWith { a, b -> a.first.compareTo(b.first, ignoreCase = true) }) {
        if (last == null || !name.equals(last, ignoreCase = true)) groups += mutableListOf<ActivityScanFilter>()
        groups.last() += filter
        last = name
    }
    val merged = groups.map { filters -> ActivityScanGroup(filters.mergePayees()) }
    val indexOfPayee = HashMap<String, Int>()
    merged.forEachIndexed { index, group ->
        group.anyOf.filterIsInstance<ActivityScanFilter.Payees>().forEach { filter -> filter.ids.forEach { indexOfPayee[it] = index } }
    }
    val none = merged.indexOfFirst { ActivityScanFilter.NoPayee in it.anyOf }
    val unknown = merged.indexOfFirst { group -> group.anyOf.any { it is ActivityScanFilter.UnknownPayee } }
    return ActivityScanOrder(
        key = PayeeOrderKey(names, noPayee, deletedPayee),
        groupCount = merged.size,
        groupOf = { row -> row.payeeId?.let { indexOfPayee[it] ?: unknown } ?: none },
        group = merged::getOrNull,
    )
}

private data class PayeeOrderKey(
    val names: Map<String, String>,
    val noPayee: String,
    val deletedPayee: String,
)

private fun List<ActivityScanFilter>.mergePayees(): List<ActivityScanFilter> {
    val ids = filterIsInstance<ActivityScanFilter.Payees>().flatMapTo(linkedSetOf()) { it.ids }
    val others = filterNot { it is ActivityScanFilter.Payees }
    return if (ids.isEmpty()) others else others + ActivityScanFilter.Payees(ids)
}

/**
 * Up to [wanted] rows the search finds after [after], read by [order]: by date, or group by group with each group newest
 * first, as today's amount and payee sorts keep equal rows. The page's [ActivityGroupedPage.next] is null when nothing is left.
 */
suspend fun LocalBudgetRepository.searchActivityRows(
    budgetId: String,
    spec: ActivitySearchSpec,
    order: ActivityScanOrder,
    wanted: Int,
    after: BudgetRecordEntity? = null,
    size: Int = ACTIVITY_SEARCH_STEP,
): ActivityGroupedPage {
    if (order.groupCount == 0) {
        val page = searchActivityPage(budgetId, spec, order.older, wanted, after?.let(::scanKeyOf), size)
        return ActivityGroupedPage(page.rows, page.rows.lastOrNull()?.takeIf { page.next != null })
    }
    ensureSearchTextCurrent()
    val rows = mutableListOf<BudgetRecordEntity>()
    var index = after?.let(order.groupOf) ?: 0
    var key = after?.let(::scanKeyOf)
    var more = false
    while (index < order.groupCount && !more) {
        currentCoroutineContext().ensureActive()
        val page = readSearchPage(budgetId, spec, true, wanted + 1 - rows.size, key, size, order.group(index))
        rows += page.rows
        more = rows.size > wanted
        key = null
        index += 1
    }
    return ActivityGroupedPage(rows.take(wanted), rows.getOrNull(wanted - 1)?.takeIf { more })
}

private fun scanKeyOf(row: BudgetRecordEntity) = ActivityScanKey(row.recordDate, row.sortOrder, row.recordId)

private const val AMOUNT_HIGH_TO_LOW = "amount-high-to-low"
private const val AMOUNT_LOW_TO_HIGH = "amount-low-to-high"
