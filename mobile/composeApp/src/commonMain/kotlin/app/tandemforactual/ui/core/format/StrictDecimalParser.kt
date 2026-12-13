package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.format.NumberUnits.DECIMAL_BASE
import app.tandemforactual.ui.core.format.NumberUnits.THOUSANDS_GROUP_SIZE

private const val MAX_PARSED_FRACTION_DIGITS = 10
private const val AMBIGUOUS_FRACTION_DIGITS = 3
private val SIGN_CHARACTERS = setOf('-', '+', '\u2212')

internal fun parseStrictMinorUnits(
    value: String,
    fractionDigits: Int,
    separators: DecimalSeparators,
): Long? {
    if (fractionDigits !in 0..MAX_PARSED_FRACTION_DIGITS || separators.primaryGroupingSize <= 0 || separators.secondaryGroupingSize <= 0) {
        return null
    }

    val (negative, signedInput) = signedAmountText(value, separators.grouping) ?: return null

    val (integerPart, fractionPart) = splitAtDecimal(signedInput, separators.decimal, fractionDigits) ?: return null
    if (integerPart.isEmpty() || fractionPart.length > fractionDigits) return null

    val integerGroups = integerPart.split(separators.grouping)
    if (integerGroups.size > 1 && !hasValidGrouping(integerGroups, separators)) return null
    if (fractionPart.isEmpty() && isAmbiguousThousands(fractionDigits, integerGroups, separators)) return null
    return signedMinorUnits(integerGroups, fractionPart, fractionDigits, negative)
}

private fun signedAmountText(
    value: String,
    grouping: Char,
): Pair<Boolean, String>? {
    val input = value.trim { it.isWhitespace() || it == '\u00A0' || it == '\u202F' }
    if (input.isEmpty()) return null
    val normalized = normalizeGroupingSeparators(input, grouping)
    val negative = normalized.first() == '-' || normalized.first() == '\u2212'
    val signedInput = if (normalized.first() in SIGN_CHARACTERS) normalized.drop(1) else normalized
    return (negative to signedInput).takeIf { signedInput.isNotEmpty() }
}

private fun splitAtDecimal(
    signedInput: String,
    decimal: Char,
    fractionDigits: Int,
): Pair<String, String>? {
    val decimalIndex = signedInput.indexOf(decimal)
    if (decimalIndex < 0) return signedInput to ""
    if (fractionDigits == 0 || signedInput.indexOf(decimal, decimalIndex + 1) >= 0) return null
    val fractionPart = signedInput.substring(decimalIndex + 1)
    return (signedInput.substring(0, decimalIndex) to fractionPart).takeIf { fractionPart.isNotEmpty() }
}

// On a three-decimal budget, “1,234” may mean either 1.234 or 1,234.
// Reject it instead of silently multiplying the user's intended amount by 1,000.
private fun isAmbiguousThousands(
    fractionDigits: Int,
    integerGroups: List<String>,
    separators: DecimalSeparators,
): Boolean =
    fractionDigits == AMBIGUOUS_FRACTION_DIGITS &&
        integerGroups.size == 2 &&
        separators.grouping in setOf('.', ',') &&
        integerGroups.first().length in 1..THOUSANDS_GROUP_SIZE &&
        integerGroups.last().length == THOUSANDS_GROUP_SIZE

private fun signedMinorUnits(
    integerGroups: List<String>,
    fractionPart: String,
    fractionDigits: Int,
    negative: Boolean,
): Long? {
    val integerDigits = integerGroups.joinToString(separator = "")
    val normalizedInteger = digitsOnly(integerDigits) ?: return null
    val normalizedFraction = digitsOnly(fractionPart) ?: return null
    val fractionalMinorUnits = normalizedFraction.padEnd(fractionDigits, '0')
    val minorUnitDigits = (normalizedInteger + fractionalMinorUnits).trimStart('0').ifEmpty { "0" }
    val signedMinorUnits =
        when {
            negative && minorUnitDigits != "0" -> "-$minorUnitDigits"
            else -> minorUnitDigits
        }
    return signedMinorUnits.toLongOrNull()
}

private fun normalizeGroupingSeparators(
    value: String,
    groupingSeparator: Char,
): String =
    buildString(value.length) {
        value.forEach { character ->
            append(if (isEquivalentGroupingSeparator(character, groupingSeparator)) groupingSeparator else character)
        }
    }

private fun isEquivalentGroupingSeparator(
    character: Char,
    groupingSeparator: Char,
): Boolean {
    if (character == groupingSeparator) return true
    val spaceSeparators = setOf(' ', '\u00A0', '\u202F', '\u2009')
    if (groupingSeparator in spaceSeparators) return character in spaceSeparators
    val apostropheSeparators = setOf('\'', '\u2018', '\u2019', '\u02BC')
    return groupingSeparator in apostropheSeparators && character in apostropheSeparators
}

private fun hasValidGrouping(
    groups: List<String>,
    separators: DecimalSeparators,
): Boolean {
    if (groups.any(String::isEmpty)) return false
    if (groups.any { digitsOnly(it) == null }) return false

    val localeGrouping =
        groups.last().length == separators.primaryGroupingSize &&
            groups.drop(1).dropLast(1).all { it.length == separators.secondaryGroupingSize } &&
            groups.first().length in 1..separators.secondaryGroupingSize
    if (localeGrouping) return true

    // Some platform formatters do not support secondary grouping (for example, en-IN).
    // Accept the conventional three-digit form too, so the displayed value can be re-entered.
    return separators.secondaryGroupingSize != separators.primaryGroupingSize &&
        groups.first().length in 1..separators.primaryGroupingSize &&
        groups.drop(1).all { it.length == separators.primaryGroupingSize }
}

private fun digitsOnly(value: String): String? {
    if (value.isEmpty()) return ""
    val result = StringBuilder(value.length)
    value.forEach { character ->
        val digit = character.digitToIntOrNull() ?: return null
        result.append(digit)
    }
    return result.toString()
}

/** Actual stores every amount in hundredths whatever the currency; a currency only changes how many decimals show. */
internal const val STORED_AMOUNT_DIGITS = 2

/** How many decimals a typed amount may have: the currency's own, up to the hundredths Actual can store. */
internal fun typedAmountDigits(currencyDigits: Int): Int = currencyDigits.coerceIn(0, STORED_AMOUNT_DIGITS)

/** A typed amount read with [typedDigits] decimals, in the hundredths Actual stores; null when it would overflow. */
internal fun storedHundredths(
    typed: Long,
    typedDigits: Int,
): Long? {
    var value = typed
    repeat(STORED_AMOUNT_DIGITS - typedDigits) {
        if (value > Long.MAX_VALUE / DECIMAL_BASE || value < Long.MIN_VALUE / DECIMAL_BASE) return null
        value *= DECIMAL_BASE
    }
    return value
}
