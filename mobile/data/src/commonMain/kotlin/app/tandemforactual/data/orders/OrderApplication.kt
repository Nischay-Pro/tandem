package app.tandemforactual.data.orders

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private val orderTag = Regex("""(?<!\S)order:(\S+)""")
private val leadingQuantity = Regex("""^\d+ × """)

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

/** An item's name for remembering its category: lowercase letters and digits, without a leading quantity. */
fun orderItemKey(name: String): String =
    name
        .replace(leadingQuantity, "")
        .lowercase()
        .filter(Char::isLetterOrDigit)
        .take(MAX_ITEM_KEY)

/**
 * The category for an item: the one the person chose for it before, else the first rule on notes that matches its
 * name and sets a category, else [fallback], such as the category the payee usually gets.
 */
fun suggestItemCategory(
    name: String,
    learned: Map<String, String>,
    rules: List<JsonObject>,
    fallback: String?,
): String? = learned[orderItemKey(name)] ?: rules.firstNotNullOfOrNull { notesRuleCategory(it, name) } ?: fallback

/** The category a rule sets when all its conditions are on notes and [notes] meets them, else null. */
internal fun notesRuleCategory(
    rule: JsonObject,
    notes: String,
): String? {
    if ((rule["tombstone"] as? JsonPrimitive)?.booleanOrNull == true) return null
    val conditions = (rule["conditions"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    if (conditions.isEmpty() || conditions.any { it.text("field") != "notes" }) return null
    val results = conditions.map { conditionMatches(it, notes.lowercase()) }
    val met = if (rule.text("conditionsOp") == "or") results.any { it } else results.all { it }
    if (!met) return null
    return (rule["actions"] as? JsonArray)
        .orEmpty()
        .filterIsInstance<JsonObject>()
        .firstOrNull { it.text("field") == "category" && it.text("op") == "set" }
        ?.text("value")
}

private fun conditionMatches(
    condition: JsonObject,
    notes: String,
): Boolean {
    val value = condition.text("value")?.lowercase()
    return when (condition.text("op")) {
        "is" -> value == notes
        "contains" -> !value.isNullOrEmpty() && value in notes
        "doesNotContain" -> !value.isNullOrEmpty() && value !in notes
        "oneOf" -> (condition["value"] as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.contentOrNull?.lowercase() == notes }
        "matches" -> value != null && runCatching { Regex(value).containsMatchIn(notes) }.getOrDefault(false)
        else -> false
    }
}

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/**
 * The transactions orders can match, from the device's records: live, not transfers and not split lines. Each carries
 * its payee's name with the payee the bank sent, and its account's name, for matching the retailer and card digits.
 */
fun orderTransactions(
    records: List<BudgetRecordEntity>,
    payees: List<BudgetRecordEntity>,
    accounts: List<BudgetRecordEntity>,
): List<OrderTransaction> {
    val payeeNames = recordNames(payees)
    val accountNames = recordNames(accounts)
    return records.mapNotNull { record ->
        val body = record.body()
        val date = record.recordDate
        val amount = record.amountMinor
        val skip = record.localDeleted || record.remoteDeleted || record.transfer == true || body?.flag("isChild") == true
        if (skip || body == null || date == null || amount == null) return@mapNotNull null
        OrderTransaction(
            id = record.recordId,
            date = date,
            amountMinor = amount,
            payee = listOfNotNull(record.payeeId?.let { payeeNames[it] }, body.text("importedPayee")).joinToString(" "),
            account = record.accountId?.let { accountNames[it] }.orEmpty(),
            notes = body.text("notes") ?: record.notes.orEmpty(),
            payeeId = record.payeeId,
            categoryId = record.categoryId,
            split = record.isParent || body.flag("isParent") || (body["subtransactions"] as? JsonArray).orEmpty().isNotEmpty(),
        )
    }
}

private fun recordNames(records: List<BudgetRecordEntity>): Map<String, String> =
    records.associate { record -> record.recordId to (record.displayName ?: record.body()?.text("name")).orEmpty() }

private fun BudgetRecordEntity.body(): JsonObject? =
    (localJson ?: remoteJson)?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

private fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true

private const val MAX_ITEM_KEY = 60
