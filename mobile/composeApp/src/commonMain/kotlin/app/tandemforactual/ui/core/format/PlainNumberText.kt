package app.tandemforactual.ui.core.format

internal const val WIDE_INTEGER_DIGITS = 15
internal const val WIDE_FRACTION_DIGITS = 18
private const val POINT = '.'
private const val MINUS = '-'
private val SIGN_CHARACTERS = setOf('-', '+', '\u2212')
private val SPACE_CHARACTERS = setOf(' ', '\u00A0', '\u202F')

/** How many digits a typed number may have before and after the point, and whether it may be negative. */
internal class NumberLimits(
    val integerDigits: Int = WIDE_INTEGER_DIGITS,
    val fractionDigits: Int = WIDE_FRACTION_DIGITS,
    val negative: Boolean = false,
)

/**
 * Numbers typed or stored as plain text: an optional "-", digits, and an optional "." with more digits. Text never goes
 * through a float or a fixed-width integer, so 15 digits before and 18 after the point keep every digit. Empty text is
 * an empty field, not zero.
 */
internal fun String.withDigit(
    digit: Int,
    limits: NumberLimits,
): String? {
    val sign = if (startsWith(MINUS)) "$MINUS" else ""
    val body = removePrefix("$MINUS")
    val point = body.indexOf(POINT)
    if (point >= 0) {
        return "$sign$body$digit".takeIf { body.length - point - 1 < limits.fractionDigits }
    }
    val whole = if (body == "0") "$digit" else "$body$digit"
    return "$sign$whole".takeIf { whole.length <= limits.integerDigits }
}

/** [this] with a point added, or null when it has one or the limits take no fraction. */
internal fun String.withPoint(limits: NumberLimits): String? {
    if (limits.fractionDigits == 0 || POINT in this) return null
    val body = removePrefix("$MINUS")
    return if (body.isEmpty()) "${if (startsWith(MINUS)) "$MINUS" else ""}0$POINT" else "$this$POINT"
}

/** [this] with its sign flipped, or null when the limits take no negative numbers. */
internal fun String.withSignFlipped(limits: NumberLimits): String? =
    if (!limits.negative) {
        null
    } else if (startsWith(MINUS)) {
        removePrefix("$MINUS")
    } else {
        "$MINUS$this"
    }

/** [this] without its last character; a lone "-" goes too, so deleting everything leaves the field empty. */
internal fun String.withoutLastCharacter(): String = dropLast(1).takeUnless { it == "$MINUS" }.orEmpty()

/** The number as stored: no trailing point and no "-0"; null for an empty field or a lone "-". */
internal fun String.canonicalNumber(): String? {
    val body = removePrefix("$MINUS").removeSuffix("$POINT")
    return when {
        body.isEmpty() -> null
        body.all { it == '0' || it == POINT } -> "0"
        else -> (if (startsWith(MINUS)) "$MINUS" else "") + body
    }
}

/** What pasting text read by a budget's number format gives. */
internal sealed interface PastedNumber {
    data class Value(
        val text: String,
    ) : PastedNumber

    data object Refused : PastedNumber
}

private class PastedParts(
    val negative: Boolean,
    val digits: String,
    val fraction: String,
)

/** The sign, whole digits and fraction digits of [pasted] when it is written in [separators]' format, else null. */
private fun splitPasted(
    pasted: String,
    separators: DecimalSeparators,
): PastedParts? {
    val input = pasted.trim { it in SPACE_CHARACTERS || it.isWhitespace() }
    val unsigned = if (input.firstOrNull() in SIGN_CHARACTERS) input.drop(1) else input
    val normalized =
        if (separators.grouping in SPACE_CHARACTERS) {
            unsigned.map { if (it in SPACE_CHARACTERS) separators.grouping else it }.joinToString("")
        } else {
            unsigned
        }
    val parts = normalized.split(separators.decimal)
    val fraction = parts.getOrNull(1).orEmpty()
    val groups = parts.first().split(separators.grouping)
    val digits = groups.joinToString("")
    val wellFormed =
        parts.size <= 2 &&
            digits.all(Char::isDigit) &&
            fraction.all(Char::isDigit) &&
            (groups.size == 1 || groups.hasValidGroupSizes(separators)) &&
            (digits.isNotEmpty() || fraction.isNotEmpty())
    return PastedParts(input.firstOrNull() in setOf(MINUS, '\u2212'), digits, fraction).takeIf { wellFormed }
}

/**
 * Reads pasted text by the budget's own marks: "1,234.56" in a comma-dot budget is 1234.56, and "1.234,56" there is
 * refused, never read as 1.234. Text past the limits is refused too.
 */
internal fun parsePastedNumber(
    pasted: String,
    separators: DecimalSeparators,
    limits: NumberLimits,
): PastedNumber {
    val parts = splitPasted(pasted, separators) ?: return PastedNumber.Refused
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

/** [this] as the budget shows it: its decimal mark, and its whole part grouped when [grouped]; a typed trailing point stays. */
internal fun String.formatPlainNumber(
    separators: DecimalSeparators,
    grouped: Boolean = true,
): String {
    val sign = if (startsWith(MINUS)) "$MINUS" else ""
    val body = removePrefix("$MINUS")
    val whole = body.substringBefore(POINT)
    val shownWhole = if (grouped) groupDigits(whole, separators) else whole
    return if (POINT in body) "$sign$shownWhole${separators.decimal}${body.substringAfter(POINT)}" else "$sign$shownWhole"
}

/** [this] in whole units of 10^-[fractionDigits], exactly, or null when it has more places than that or overflows a Long. */
internal fun String.plainNumberToUnits(fractionDigits: Int): Long? {
    val number = canonicalNumber() ?: return null
    val sign = if (number.startsWith(MINUS)) -1L else 1L
    val body = number.removePrefix("$MINUS")
    val whole = body.substringBefore(POINT)
    val fraction = if (POINT in body) body.substringAfter(POINT) else ""
    if (fraction.length > fractionDigits) return null
    val units = (whole + fraction.padEnd(fractionDigits, '0')).toLongOrNull() ?: return null
    return sign * units
}

/** [units] of 10^-[fractionDigits] as plain text, such as 525 with 2 decimals as "5.25". */
internal fun unitsToPlainNumber(
    units: Long,
    fractionDigits: Int,
): String {
    val digits = units.toString().removePrefix("$MINUS").padStart(fractionDigits + 1, '0')
    val whole = digits.dropLast(fractionDigits)
    val fraction = digits.takeLast(fractionDigits).trimEnd('0')
    val number = if (fraction.isEmpty() || fractionDigits == 0) whole else "$whole$POINT$fraction"
    return if (units < 0) "$MINUS$number" else number
}
