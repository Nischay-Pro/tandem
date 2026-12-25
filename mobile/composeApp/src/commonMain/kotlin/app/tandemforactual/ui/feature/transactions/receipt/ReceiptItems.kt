package app.tandemforactual.ui.feature.transactions.receipt

import app.tandemforactual.data.orders.spreadProportionally
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft

/** One priced line read from a receipt: what was bought and what it cost, in minor units. */
internal data class ReceiptLineItem(
    val name: String,
    val amountMinor: Long,
)

/** The category picked for a receipt item, or that it was left out because it isn't really an item. */
internal data class ReceiptItemChoice(
    val categoryId: String = "",
    val categoryName: String = "",
    val leftOut: Boolean = false,
)

private val itemsEnd =
    Regex(
        """\b(sub\s*-?\s*total|total|totaal|summe|gesamt|montant|importe|totale|amount\s*due|balance(\s*due)?|to\s*pay)\b""",
        RegexOption.IGNORE_CASE,
    )
private val notAnItem =
    Regex(
        """\b(tax|vat|gst|hst|pst|tip|gratuity|service\s*charge|fees?|shipping|delivery|handling|postage|discount|coupon|savings?|""" +
            """saved|promo|rounding|change|cash|visa|mastercard|amex|debit|credit|tender(ed)?|paid|payment|points|qty|items?|date|""" +
            """datum|fecha|data|tijd|uhrzeit|zeit|hora|ora|(?<!-)time|tel|phone)\b""",
        RegexOption.IGNORE_CASE,
    )
private val dateStamp = Regex("""\b\d{1,2}[-/.]\d{1,2}[-/.](\d{4}|\d{2})\b|\b\d{4}[-/.]\d{1,2}[-/.]\d{1,2}\b""")
private val leadingQuantity = Regex("""^\d+(?:[.,]\d+)?\s*[x@×](?=\s|\d)\s*(\d+[.,]\d{2}\s+)?""", RegexOption.IGNORE_CASE)
private val trailingQuantity = Regex("""\s\d+(?:[.,]\d+)?\s*[x@×]\s*(\d+[.,]\d{2})?\s*(ea|each)?$""", RegexOption.IGNORE_CASE)
private val leadingCode = Regex("""^\d{4,}\s+""")
private val edgeMarks = charArrayOf('*', '-', '=', '#', '.', ':', '$', '€', '£', '¥', '₹', ' ')

/**
 * The items on a receipt, top to bottom: lines that end in a price and name something, up to the subtotal or total.
 * Tax, tips, discounts and payment lines are left out, since a split spreads them over the items instead.
 */
internal fun parseReceiptItems(lines: List<String>): List<ReceiptLineItem> {
    val items = mutableListOf<ReceiptLineItem>()
    for (raw in lines) {
        val line = raw.trim()
        val price = money.findAll(line).lastOrNull()
        val label = price?.let { line.substring(0, it.range.first) }
        if (label != null && itemsEnd.containsMatchIn(label) && items.isNotEmpty()) break
        if (price != null && label != null) receiptLineItem(line, label, price)?.let { items += it }
    }
    return items
}

private fun receiptLineItem(
    line: String,
    label: String,
    price: MatchResult,
): ReceiptLineItem? {
    val skipped =
        itemsEnd.containsMatchIn(label) ||
            notAnItem.containsMatchIn(label) ||
            dateStamp.containsMatchIn(line) ||
            isCredit(line, price.range)
    val name = itemName(label)
    val whole = price.groupValues[1].filter(Char::isDigit).toLongOrNull()
    if (skipped || name == null || whole == null) return null
    val amount = whole * HUNDREDTHS_PER_UNIT + price.groupValues[2].toLong()
    return if (amount > 0) ReceiptLineItem(name, amount) else null
}

/** A price written as a credit: `-1.00`, `1.00-` or `(1.00)`. */
private fun isCredit(
    line: String,
    price: IntRange,
): Boolean {
    val before = line.substring(0, price.first).trimEnd().lastOrNull()
    val after = line.substring(price.last + 1).trimStart().firstOrNull()
    return before == '-' || before == '(' || after == '-'
}

private fun itemName(label: String): String? {
    val name =
        label
            .trim()
            .replace(leadingCode, "")
            .replace(leadingQuantity, "")
            .replace(trailingQuantity, "")
            .replace(Regex("""\s+"""), " ")
            .trim(*edgeMarks)
    if (name.count(Char::isLetter) < 2) return null
    return if (name.none(Char::isLowerCase)) capitalizeWords(name) else name
}

/**
 * The split for a receipt's items once each has a category: their shares of [totalMinor], one line per category in the
 * order the categories first appear. Null until every kept item has a category and they cover at least two categories.
 */
internal fun receiptItemSplit(
    items: List<ReceiptLineItem>,
    choices: List<ReceiptItemChoice>,
    totalMinor: Long,
    format: (Long) -> String,
): TransactionSplitDraft? {
    val kept = items.zip(choices).filterNot { it.second.leftOut }
    if (kept.isEmpty() || kept.any { it.second.categoryId.isBlank() } || totalMinor <= 0) return null
    val shares = spreadProportionally(kept.map { it.first.amountMinor }, totalMinor)
    val byCategory = linkedMapOf<String, Pair<String, Long>>()
    kept.zip(shares).forEach { (item, share) ->
        val (name, sum) = byCategory[item.second.categoryId] ?: (item.second.categoryName to 0L)
        byCategory[item.second.categoryId] = name to sum + share
    }
    if (byCategory.size < 2 || byCategory.values.any { it.second == 0L }) return null
    return TransactionSplitDraft(
        byCategory.entries.mapIndexed { index, (id, line) -> SplitLine(index + 1, format(line.second), id, line.first) },
    )
}
