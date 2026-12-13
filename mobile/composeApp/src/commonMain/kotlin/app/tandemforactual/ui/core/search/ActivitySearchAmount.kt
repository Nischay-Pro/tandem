package app.tandemforactual.ui.core.search

import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT

/** A typed amount in the hundredths Actual stores for every currency, reading the budget's own decimal mark first. */
internal fun parseActivitySearchAmount(
    value: String,
    currencyCode: String? = null,
    numberFormat: String? = null,
): Long? {
    val code = currencyCode?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{3}")) }
    val codePattern =
        code?.let {
            Regex("(?i)^(?:${Regex.escape(it)}\\s*)|(?:\\s*${Regex.escape(it)})$")
        }
    val ungrouped =
        (codePattern?.replace(value.trim(), "") ?: value.trim())
            .replace(Regex("R\\$|[$€£¥₹₩]"), "")
            .replace(Regex("[\\s'’]"), "")
            .trim()
    val normalized =
        when (activitySearchDecimalMark(ungrouped, budgetDecimalMark(numberFormat))) {
            '.' -> ungrouped.replace(",", "")
            ',' -> ungrouped.replace(".", "").replace(',', '.')
            else -> ungrouped.replace(",", "").replace(".", "")
        }
    if (!normalized.matches(Regex("""[+-]?(?:\d+(?:\.\d{0,2})?|\.\d{1,2})"""))) return null
    val wholeText = normalized.substringBefore('.').trimStart('+', '-')
    val whole = wholeText.ifEmpty { "0" }.toLongOrNull() ?: return null
    val cents = normalized.substringAfter('.', "").padEnd(2, '0').toLong()
    if (whole > (Long.MAX_VALUE - cents) / HUNDREDTHS_PER_UNIT) return null
    return whole * HUNDREDTHS_PER_UNIT + cents
}

private fun budgetDecimalMark(numberFormat: String?): Char? =
    when (numberFormat) {
        DOT_COMMA_NUMBER_FORMAT, SPACE_COMMA_NUMBER_FORMAT -> ','
        COMMA_DOT_NUMBER_FORMAT, APOSTROPHE_DOT_NUMBER_FORMAT, COMMA_DOT_IN_NUMBER_FORMAT -> '.'
        else -> null
    }

/** Which mark is the decimal one: the last of two different marks, or a lone mark not followed by a group of three digits. */
private fun activitySearchDecimalMark(
    text: String,
    budgetMark: Char?,
): Char? {
    val lastDot = text.lastIndexOf('.')
    val lastComma = text.lastIndexOf(',')
    if (lastDot < 0 && lastComma < 0) return null
    val mark = if (lastDot > lastComma) '.' else ','
    if (lastDot >= 0 && lastComma >= 0) return mark
    if (text.count { it == mark } > 1) return null
    val groupOfThree = text.length - text.lastIndexOf(mark) - 1 == 3
    return if (groupOfThree && mark != budgetMark) null else mark
}
