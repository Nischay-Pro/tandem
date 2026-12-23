package app.tandemforactual.ui.core.format

private const val POINT = '.'
private const val MINUS = '-'
private val SIGN_CHARACTERS = setOf('-', '+', '\u2212')
private val SPACE_CHARACTERS = setOf(' ', '\u00A0', '\u202F')
private val APOSTROPHES = setOf('\'', '\u2019')

/** What pasting text read by a budget's number format gives. */
internal sealed interface PastedNumber {
    data class Value(
        val text: String,
    ) : PastedNumber

    data object Refused : PastedNumber
}

/**
 * What a kind accepts when pasted. [bareGrouping] lets "1,234" be a grouped whole number, which money does; a rate or
 * quantity refuses it, since main's fields read such text as 1.234. [trailingPercent] drops one "%" after the number.
 */
internal class PasteRules(
    val bareGrouping: Boolean = true,
    val trailingPercent: Boolean = false,
)

private class PastedParts(
    val negative: Boolean,
    val digits: String,
    val fraction: String,
)

/** The sign, whole digits and fraction digits of [pasted] when it is written in [separators]' format, else null. */
private fun splitPasted(
    pasted: String,
    separators: DecimalSeparators,
    bareGrouping: Boolean,
): PastedParts? {
    val input = pasted.trim { it in SPACE_CHARACTERS || it.isWhitespace() }
    val unsigned = (if (input.firstOrNull() in SIGN_CHARACTERS) input.drop(1) else input).asciiDigits()
    val normalized = unsigned.map { separators.sameMarkAs(it) }.joinToString("")
    val parts = normalized.split(separators.decimal)
    val fraction = parts.getOrNull(1).orEmpty()
    val groups = parts.first().split(separators.grouping)
    val digits = groups.joinToString("")
    val wellFormed =
        parts.size <= 2 &&
            digits.all { it in '0'..'9' } &&
            fraction.all { it in '0'..'9' } &&
            (groups.size == 1 || groups.hasValidGroupSizes(separators)) &&
            (groups.size == 1 || bareGrouping || parts.size == 2) &&
            (digits.isNotEmpty() || fraction.isNotEmpty())
    return PastedParts(input.firstOrNull() in setOf(MINUS, '\u2212'), digits, fraction).takeIf { wellFormed }
}

/** The grouping mark when [mark] is a space or an apostrophe of the same kind as the budget's, else [mark]. */
private fun DecimalSeparators.sameMarkAs(mark: Char): Char =
    when {
        mark in SPACE_CHARACTERS && grouping in SPACE_CHARACTERS -> grouping
        mark in APOSTROPHES && grouping in APOSTROPHES -> grouping
        else -> mark
    }

/** [this] with every Unicode digit, such as Arabic-Indic or Devanagari ones, written as its ASCII digit. */
private fun String.asciiDigits(): String = map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")

/**
 * Reads pasted text by the budget's own marks: "1,234.56" in a comma-dot budget is 1234.56, and "1.234,56" there is
 * refused, never read as 1.234. Text past the limits is refused too.
 */
internal fun parsePastedNumber(
    pasted: String,
    separators: DecimalSeparators,
    limits: NumberLimits,
    rules: PasteRules = PasteRules(),
): PastedNumber {
    val text = if (rules.trailingPercent) pasted.trim().removeSuffix("%") else pasted
    val parts = splitPasted(text, separators, rules.bareGrouping) ?: return PastedNumber.Refused
    val fits =
        (!parts.negative || limits.negative) &&
            parts.digits.trimStart('0').length <= limits.integerDigits &&
            parts.fraction.length <= limits.fractionDigits
    if (!fits) return PastedNumber.Refused
    val sign = if (parts.negative) "$MINUS" else ""
    val fraction = if (parts.fraction.isEmpty()) "" else "$POINT${parts.fraction}"
    return PastedNumber.Value("$sign${parts.digits.ifEmpty { "0" }}$fraction".canonicalNumber() ?: "0")
}

private fun List<String>.hasValidGroupSizes(separators: DecimalSeparators): Boolean =
    last().length == separators.primaryGroupingSize &&
        drop(1).dropLast(1).all { it.length == separators.secondaryGroupingSize } &&
        first().length in 1..maxOf(separators.primaryGroupingSize, separators.secondaryGroupingSize)
