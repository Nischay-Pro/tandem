package app.tandemforactual.data.actual

import app.tandemforactual.data.store.BudgetDisplaySettings

private val MONTH_NAMES =
    listOf(
        "January",
        "February",
        "March",
        "April",
        "May",
        "June",
        "July",
        "August",
        "September",
        "October",
        "November",
        "December",
    )

/** Actual's `addMovementNotes`: appends a "Reassigned" line to the month's budget note. */
internal fun ActualBudgetEdits.addMovementNote(
    month: String,
    amount: Long,
    fromCategoryId: String,
    toCategoryId: String,
) {
    val day = today()
    val displayDay = "${MONTH_NAMES[day.substring(5, 7).toInt() - 1]} ${day.substring(8, 10)}"
    val existing = monthNote(month)?.takeIf { it.isNotEmpty() }
    val line = "${movementLineStart(amount, fromCategoryId, toCategoryId)}$displayDay"
    writer.update("notes", ActualNoteIds.month(month), mapOf("note" to "${existing?.let { "$it\n" }.orEmpty()}$line"))
}

/** Takes the last Reassigned line [addMovementNote] wrote for this move, on any day, back out of the month's note. */
internal fun ActualBudgetEdits.removeMovementNote(
    month: String,
    amount: Long,
    fromCategoryId: String,
    toCategoryId: String,
) {
    val lines = monthNote(month)?.split("\n") ?: return
    val start = movementLineStart(amount, fromCategoryId, toCategoryId)
    val index = lines.indexOfLast { it.startsWith(start) }
    if (index < 0) return
    writer.update("notes", ActualNoteIds.month(month), mapOf("note" to lines.filterIndexed { i, _ -> i != index }.joinToString("\n")))
}

private fun ActualBudgetEdits.monthNote(month: String): String? =
    db.first("SELECT note FROM notes WHERE id = ?", ActualNoteIds.month(month))?.get("note") as String?

private fun ActualBudgetEdits.movementLineStart(
    amount: Long,
    fromCategoryId: String,
    toCategoryId: String,
): String {
    val preferences = db.query("SELECT id, value FROM preferences").associate { it["id"] as String to it["value"] as String? }
    val displayAmount = formatActualAmount(amount, budgetDisplaySettings(preferences))
    val names = categories().associate { it["id"] as String to it["name"] as String? }
    return "- Reassigned $displayAmount from ${names[fromCategoryId]} → ${names[toCategoryId]} on "
}

/** Actual's `integerToCurrencyWithDecimal` with a currency code: the budget's number format at the currency's decimal places. */
internal fun formatActualAmount(
    amount: Long,
    settings: BudgetDisplaySettings,
): String {
    val places = settings.currencyFractionDigits.coerceIn(0, 6)
    val (group, decimal) =
        when (settings.numberFormat) {
            "dot-comma" -> "." to ","
            "space-comma" -> " " to ","
            "apostrophe-dot" -> "’" to "."
            else -> "," to "."
        }
    val magnitude = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
    val scaled =
        if (places >= 2) {
            magnitude * pow10(places - 2)
        } else {
            val divisor = pow10(2 - places)
            (magnitude + divisor / 2) / divisor
        }
    val unit = pow10(places)
    val digits = (scaled / unit).toString()
    val whole =
        if (settings.numberFormat == "comma-dot-in" && digits.length > 3) {
            groupDigits(digits.dropLast(3), 2, group) + group + digits.takeLast(3)
        } else {
            groupDigits(digits, 3, group)
        }
    val fraction = if (places > 0) decimal + (scaled % unit).toString().padStart(places, '0') else ""
    return (if (amount < 0 && scaled != 0L) "-" else "") + whole + fraction
}

private fun groupDigits(
    digits: String,
    size: Int,
    separator: String,
): String =
    digits
        .reversed()
        .chunked(size)
        .joinToString(separator)
        .reversed()

private fun pow10(exponent: Int): Long = (1..exponent).fold(1L) { acc, _ -> acc * DECIMAL_BASE }

private const val DECIMAL_BASE = 10L
