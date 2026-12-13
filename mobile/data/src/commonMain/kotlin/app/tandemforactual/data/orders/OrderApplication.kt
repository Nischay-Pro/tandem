package app.tandemforactual.data.orders

import kotlin.math.abs
import kotlin.math.floor

private val orderTag = Regex("""(?<!\S)order:(\S+)""")

/** The charge keys a transaction's notes carry as `order:` tags. */
fun orderTags(notes: String?): Set<String> = notes?.let { text -> orderTag.findAll(text).map { it.groupValues[1] }.toSet() }.orEmpty()

/** [notes] with an `order:` tag for each of [keys] it doesn't carry yet, after what is already there. */
fun withOrderTags(
    notes: String?,
    keys: List<String>,
): String {
    val present = orderTags(notes)
    val added = keys.distinct().filterNot { it in present }.joinToString(" ") { "order:$it" }
    return listOf(notes.orEmpty().trimEnd(), added).filter(String::isNotEmpty).joinToString(" ")
}

/** One part of a split written from an order: an item's share of the transaction, its category and its name as notes. */
data class OrderSplitLine(
    val amountMinor: Long,
    val categoryId: String?,
    val notes: String,
)

/**
 * What confirming a match writes to its transaction: the notes with the order tags, and either split lines, one per item,
 * or for a single item the category to set. A null [categoryId] with no lines leaves the category as it is.
 */
data class OrderApplication(
    val transactionId: String,
    val notes: String,
    val lines: List<OrderSplitLine>,
    val categoryId: String?,
)

/**
 * The write for [match] on [transaction], with [categories] chosen for the match's items in order. Each item gets its
 * share of the transaction's amount by price, so tax, shipping, discounts and a gift card's part land on the items too.
 */
fun orderApplication(
    match: OrderMatch,
    transaction: OrderTransaction,
    categories: List<String?>,
): OrderApplication {
    val items = match.items
    val sign = if (transaction.amountMinor < 0) -1 else 1
    val shares = spreadProportionally(items.map { it.amountMinor }, abs(transaction.amountMinor))
    val lines =
        items.indices
            .filter { shares[it] != 0L }
            .map { OrderSplitLine(shares[it] * sign, categories.getOrNull(it), items[it].name) }
    val notes = withOrderTags(transaction.notes, match.charges.map { it.charge.key })
    return if (lines.size >= 2) {
        OrderApplication(transaction.id, notes, lines, null)
    } else {
        OrderApplication(transaction.id, notes, emptyList(), lines.singleOrNull()?.categoryId)
    }
}

/**
 * Shares [total] across [amounts] in proportion to each, rounded to whole minor units and still adding up to [total]:
 * the units lost to rounding go to the largest remainders, earlier amounts first on a tie.
 */
fun spreadProportionally(
    amounts: List<Long>,
    total: Long,
): List<Long> {
    val sum = amounts.sum()
    if (sum <= 0) return amounts.map { 0L }
    val exact = amounts.map { total * (it.toDouble() / sum) }
    val shares = exact.map { floor(it).toLong() }.toMutableList()
    val order = exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }
    var left = total - shares.sum()
    for (index in order) {
        if (left <= 0) break
        shares[index] += 1
        left--
    }
    return shares
}
