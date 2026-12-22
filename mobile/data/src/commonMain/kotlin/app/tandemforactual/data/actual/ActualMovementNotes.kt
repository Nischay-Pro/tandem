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

/** Actual's `addMovementNotes`: appends a "Reassigned" line for [moved] to the month's budget note. */
internal fun ActualBudgetEdits.addMovementNote(
    month: String,
    moved: MovedMoney,
) {
    val day = today()
    val displayDay = "${MONTH_NAMES[day.substring(5, 7).toInt() - 1]} ${day.substring(8, 10)}"
    val existing = monthNote(month)?.takeIf { it.isNotEmpty() }
    val line = "${movementLineStarts(moved).first()}$displayDay"
    writer.update("notes", ActualNoteIds.month(month), mapOf("note" to "${existing?.let { "$it\n" }.orEmpty()}$line"))
}

/**
 * Takes the last Reassigned line for [moved], on any day, back out of the month's note: the one Tandem wrote with the app's
 * amount format, or one in Actual's own format.
 */
internal fun ActualBudgetEdits.removeMovementNote(
    month: String,
    moved: MovedMoney,
) {
    val lines = monthNote(month)?.split("\n") ?: return
    val starts = movementLineStarts(moved)
    val index = lines.indexOfLast { line -> starts.any { line.startsWith(it) } }
    if (index < 0) return
    writer.update("notes", ActualNoteIds.month(month), mapOf("note" to lines.filterIndexed { i, _ -> i != index }.joinToString("\n")))
}

private fun ActualBudgetEdits.monthNote(month: String): String? =
    db.first("SELECT note FROM notes WHERE id = ?", ActualNoteIds.month(month))?.get("note") as String?

/** How a Reassigned line for [moved] starts: with its [MovedMoney.noteAmount] first, then with Actual's own amount format. */
private fun ActualBudgetEdits.movementLineStarts(moved: MovedMoney): List<String> {
    val preferences = db.query("SELECT id, value FROM preferences").associate { it["id"] as String to it["value"] as String? }
    val actualAmount = formatActualAmount(moved.amount, budgetDisplaySettings(preferences))
    val names = categories().associate { it["id"] as String to it["name"] as String? } + (ACTUAL_TO_BUDGET_ID to TO_BUDGET_NAME)
    return listOfNotNull(moved.noteAmount, actualAmount).map { amount ->
        "- Reassigned $amount from ${names[moved.fromCategoryId]} → ${names[moved.toCategoryId]} on "
    }
}

private const val TO_BUDGET_NAME = "To Budget"

/** Actual's `integerToCurrencyWithDecimal` with a currency code: the budget's number format at the currency's decimal places. */
internal fun formatActualAmount(
    amount: Long,
    settings: BudgetDisplaySettings,
): String {
    val places = settings.currencyFractionDigits.coerceIn(0, 6)
    val (group, decimal) =
        when (settings.numberFormat) {
            "dot-comma" -> "." to ","
            "space-comma" -> "\u202F" to ","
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
