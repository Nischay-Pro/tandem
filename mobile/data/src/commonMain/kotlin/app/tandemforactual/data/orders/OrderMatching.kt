package app.tandemforactual.data.orders

import app.tandemforactual.data.actual.ActualDates
import kotlin.math.abs

/**
 * A bank transaction as the matcher sees it; [payee] holds the payee's name and the payee the bank sent. A [split]
 * transaction is never matched, since its lines already carry categories.
 */
data class OrderTransaction(
    val id: String,
    val date: String,
    val amountMinor: Long,
    val payee: String,
    val account: String,
    val notes: String,
    val payeeId: String?,
    val categoryId: String?,
    val split: Boolean,
)

/** One charge of one order. */
data class OrderCharge(
    val order: RetailOrder,
    val charge: RetailCharge,
)

/**
 * How sure a match is. [CONFIDENT] has one clear transaction to confirm; [CHOOSE] has several the person picks from;
 * [PARTIAL] offers smaller payments from the retailer for an order paid partly by gift card or another card; [UNMATCHED]
 * found nothing yet.
 */
enum class OrderMatchKind {
    CONFIDENT,
    CHOOSE,
    PARTIAL,
    UNMATCHED,
}

/** Charges, of one order or several paid together, and the transactions that could be their payment, best first. */
data class OrderMatch(
    val charges: List<OrderCharge>,
    val kind: OrderMatchKind,
    val candidates: List<OrderTransaction>,
) {
    val key: String get() = charges.joinToString("+") { it.charge.key }
    val date: String get() = charges.minOf { it.charge.date }
    val amountMinor: Long get() = charges.sumOf { it.charge.amountMinor }
    val items: List<RetailItem> get() = charges.flatMap { it.charge.items }
}

/** Every charge sorted into matches to review, charges already applied to a transaction, and charges set aside. */
data class OrderMatching(
    val matches: List<OrderMatch>,
    val applied: List<OrderCharge>,
    val dismissed: List<OrderCharge>,
)

/** How many days before a charge's date its payment may post, for time zones and early holds. */
const val ORDER_DAYS_BEFORE = 3

/** How many days after a charge's date its payment may post. */
const val ORDER_DAYS_AFTER = 10

/** How many days after a refund's date it may reach the card. */
const val REFUND_DAYS_AFTER = 30

private const val MAX_COMBINED = 3
private const val MAX_PARTIAL_CANDIDATES = 5

/**
 * Matches orders' charges to transactions with the same amount and a date in the charge's window. The same input always
 * gives the same result: orders and transactions are taken in date and id order. A transaction already carrying an order
 * tag counts its charges as applied and is never offered again. A match is confident only when its transaction is from the
 * retailer (by payee, or card digits in the account) and the only one left in reach, with no other charge left with only it.
 */
fun matchOrders(
    orders: List<RetailOrder>,
    transactions: List<OrderTransaction>,
): OrderMatching {
    val applied = transactions.flatMap { orderTags(it.notes) }.toSet()
    val all =
        orders
            .sortedWith(compareBy({ it.date }, { it.recordId }))
            .flatMap { order -> order.charges.map { OrderCharge(order, it) } }
    val pending = all.filter { it.charge.key !in applied && it.charge.key !in it.order.dismissed }
    val free =
        transactions
            .filter {
                !it.split && orderTags(it.notes).isEmpty() && it.amountMinor != 0L
            }.sortedWith(compareBy({ it.date }, { it.id }))
    val matcher = Matcher(pending, free)
    return OrderMatching(
        matcher.run(),
        all.filter { it.charge.key in applied },
        all.filter { it.charge.key !in applied && it.charge.key in it.order.dismissed },
    )
}

private class Matcher(
    val pending: List<OrderCharge>,
    val free: List<OrderTransaction>,
) {
    private val fit = ChargeFit()
    private val byAmount = free.groupBy { it.amountMinor }
    private val exact =
        pending.associateWith { charge -> byAmount[charge.charge.amountMinor].orEmpty().filter { fit.inWindow(charge, it) } }
    val used = mutableSetOf<String>()
    val matches = mutableListOf<OrderMatch>()
    val left = pending.toMutableList()

    fun run(): List<OrderMatch> {
        confidentSingles()
        choices()
        wholeOrders()
        combinedOrders()
        partials()
        left.forEach { matches += OrderMatch(listOf(it), OrderMatchKind.UNMATCHED, emptyList()) }
        return matches.sortedWith(compareBy({ it.kind }, { it.date }, { it.key }))
    }

    private fun confidentSingles() {
        do {
            val open = left.associateWith { charge -> exact.getValue(charge).filter { it.id !in used && fit.strong(charge, it) } }
            val onlyChoices =
                open.values
                    .mapNotNull { it.singleOrNull()?.id }
                    .groupingBy { it }
                    .eachCount()
            val sure = left.firstOrNull { charge -> open.getValue(charge).singleOrNull()?.let { onlyChoices[it.id] == 1 } == true }
            if (sure != null) assign(listOf(sure), OrderMatchKind.CONFIDENT, open.getValue(sure))
        } while (sure != null)
    }

    private fun choices() {
        left.toList().forEach { charge ->
            val open = exact.getValue(charge).filter { it.id !in used }.sortedWith(fit.rank(charge))
            if (open.isNotEmpty()) {
                left -= charge
                matches += OrderMatch(listOf(charge), OrderMatchKind.CHOOSE, open)
            }
        }
        used += exact.values.flatten().map { it.id }
    }

    private fun wholeOrders() {
        left.groupBy { it.order.recordId }.forEach { (_, charges) ->
            val purchases = charges.filter { !it.charge.refund }
            if (purchases.size < 2) return@forEach
            val total = purchases.sumOf { it.charge.amountMinor }
            val found =
                free.filter {
                    it.id !in used && it.amountMinor == total &&
                        purchases.any { c -> fit.inWindow(c, it) && fit.strong(c, it) }
                }
            if (found.isNotEmpty()) {
                val kind = if (found.size == 1) OrderMatchKind.CONFIDENT else OrderMatchKind.CHOOSE
                assign(purchases, kind, found.sortedWith(fit.rank(purchases.first())))
            }
        }
    }

    private fun combinedOrders() {
        free.filter { it.id !in used }.forEach { transaction ->
            val refund = transaction.amountMinor > 0
            val reach = left.filter { it.charge.refund == refund && fit.inWindow(it, transaction) && fit.strong(it, transaction) }
            val combos = combinations(reach, transaction.amountMinor)
            combos.singleOrNull()?.let { assign(it, OrderMatchKind.CONFIDENT, listOf(transaction)) }
        }
    }

    private fun combinations(
        charges: List<OrderCharge>,
        amount: Long,
    ): List<List<OrderCharge>> {
        val found = mutableListOf<List<OrderCharge>>()

        fun extend(
            from: Int,
            chosen: List<OrderCharge>,
            sum: Long,
        ) {
            if (chosen.size >= 2 && sum == amount) found += chosen
            if (chosen.size == MAX_COMBINED || found.size > 1) return
            for (index in from until charges.size) {
                val next = charges[index]
                val sameOrder = chosen.any { it.order.recordId == next.order.recordId }
                if (!sameOrder) extend(index + 1, chosen + next, sum + next.charge.amountMinor)
            }
        }

        extend(0, emptyList(), 0)
        return found
    }

    private fun partials() {
        left.filter { it.order.splitPayment && !it.charge.refund }.forEach { charge ->
            val smaller =
                free
                    .filter {
                        it.id !in used &&
                            it.amountMinor < 0 &&
                            it.amountMinor > charge.charge.amountMinor &&
                            fit.inWindow(charge, it) &&
                            fit.strong(charge, it)
                    }.sortedWith(fit.rank(charge))
                    .take(MAX_PARTIAL_CANDIDATES)
            if (smaller.isNotEmpty()) {
                left -= charge
                matches += OrderMatch(listOf(charge), OrderMatchKind.PARTIAL, smaller)
            }
        }
    }

    private fun assign(
        charges: List<OrderCharge>,
        kind: OrderMatchKind,
        candidates: List<OrderTransaction>,
    ) {
        left -= charges.toSet()
        if (kind == OrderMatchKind.CONFIDENT) used += candidates.single().id
        matches += OrderMatch(charges, kind, candidates)
    }
}

/** How well a transaction fits an order's charge: within its dates, and from its retailer or card. */
private class ChargeFit {
    private val days = HashMap<String, Long>()
    private val retailerPayees = HashMap<Pair<String, String>, Boolean>()

    fun inWindow(
        charge: OrderCharge,
        transaction: OrderTransaction,
    ): Boolean {
        val gap = dayOf(transaction.date) - dayOf(charge.charge.date)
        val after = if (charge.charge.refund) REFUND_DAYS_AFTER else ORDER_DAYS_AFTER
        return gap in -ORDER_DAYS_BEFORE..after
    }

    fun rank(charge: OrderCharge): Comparator<OrderTransaction> =
        compareBy(
            { !strong(charge, it) },
            { abs(dayOf(it.date) - dayOf(charge.charge.date)) },
            { it.date },
            { it.id },
        )

    private fun dayOf(date: String): Long = days.getOrPut(date) { ActualDates.dayNumber(ActualDates.toInt(date)) }

    /** True when the transaction is from the order's retailer by payee, or paid with the order's card. */
    fun strong(
        charge: OrderCharge,
        transaction: OrderTransaction,
    ): Boolean {
        val digits = charge.order.cardDigits
        val retailer = charge.order.retailer
        return retailerPayees.getOrPut(retailer to transaction.payee) { retailerMatches(retailer, transaction.payee) } ||
            (digits != null && listOf(transaction.account, transaction.payee, transaction.notes).any { digits in it })
    }
}

private val retailerAliases =
    mapOf(
        "amazon" to listOf("amazon", "amzn"),
        "walmart" to listOf("walmart", "wmsupercenter", "walmrt"),
    )

/** True when [payee] names [retailer]: its full name, its first word, or a known short form such as `AMZN`. */
fun retailerMatches(
    retailer: String,
    payee: String,
): Boolean {
    val text = retailerKey(payee)
    val key = retailerKey(retailer)
    if (key.isEmpty() || text.isEmpty()) return false
    val firstWord = retailer.split(' ', '-', '.').map(::retailerKey).firstOrNull { it.length >= 3 }
    val names = listOfNotNull(key, firstWord) + retailerAliases[key].orEmpty() + firstWord?.let { retailerAliases[it] }.orEmpty()
    return names.any { it in text }
}
