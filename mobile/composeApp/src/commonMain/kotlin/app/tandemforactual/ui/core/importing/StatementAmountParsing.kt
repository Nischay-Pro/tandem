package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DECIMAL_BASE
import app.tandemforactual.ui.core.PARSE_ERROR_EXCERPT_LENGTH
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_amount_decimals
import app.tandemforactual.ui.generated.resources.accounts_import_amount_missing
import app.tandemforactual.ui.generated.resources.accounts_import_amount_separators
import app.tandemforactual.ui.generated.resources.accounts_import_amount_too_large
import app.tandemforactual.ui.generated.resources.accounts_import_amount_unreadable
import org.jetbrains.compose.resources.StringResource

internal fun parseOptionalMoney(
    value: String,
    currencyFractionDigits: Int,
    numberFormat: String?,
): Long? = value.takeIf(String::isNotBlank)?.let { parseMoney(it, currencyFractionDigits, numberFormat) }

internal fun parseMoney(
    value: String,
    currencyFractionDigits: Int,
    numberFormat: String?,
): Long {
    val trimmed = value.trim()
    if (trimmed.isBlank()) throw StatementImportParseException(Res.string.accounts_import_amount_missing)
    val (negative, unsigned) = signedAmountText(trimmed)
    val numeric = amountMarks(unsigned, value, trimmed)
    val decimalSeparator = decimalSeparatorOf(numeric, currencyFractionDigits, numberFormat ?: COMMA_DOT_NUMBER_FORMAT, trimmed)
    val split = decimalSeparator?.let(numeric::lastIndexOf) ?: -1
    val wholeText = if (split >= 0) numeric.substring(0, split) else numeric
    val fractionDigits = if (split >= 0) numeric.substring(split + 1).filter(Char::isDigit) else ""
    return storedAmount(negative, wholeText.filter(Char::isDigit), fractionDigits, currencyFractionDigits)
}

/** OFX's machine-written amount: an optional sign, digits and a `.` or `,` decimal mark, never grouped. */
internal fun parseOfxAmount(
    value: String,
    currencyFractionDigits: Int,
): Long {
    val trimmed = value.trim()
    val match = ofxAmount.matchEntire(trimmed) ?: throw invalidAmount(trimmed)
    val (sign, wholeDigits, fraction) = match.destructured
    checkOfxDigits(trimmed, wholeDigits, fraction, currencyFractionDigits)
    return storedAmount(sign == "-", wholeDigits, fraction, currencyFractionDigits)
}

private fun checkOfxDigits(
    trimmed: String,
    wholeDigits: String,
    fraction: String,
    currencyFractionDigits: Int,
) {
    if (wholeDigits.isEmpty() && fraction.isEmpty()) throw invalidAmount(trimmed)
    if (fraction.drop(currencyFractionDigits).any { it != '0' }) throw invalidAmount(trimmed, Res.string.accounts_import_amount_decimals)
}

private val ofxAmount = Regex("^([+-]?)(\\d*)(?:[.,](\\d*))?$")

private fun amountMarks(
    unsigned: String,
    value: String,
    trimmed: String,
): String {
    if (unsigned.any { !it.isAmountMark() && !it.isWhitespace() }) throw invalidAmount(trimmed)
    val numeric = withoutApostropheGrouping(unsigned.filter { it.isAmountMark() }, trimmed)
    if (numeric.isBlank()) throw invalidAmount(value)
    return numeric
}

private fun storedAmount(
    negative: Boolean,
    wholeDigits: String,
    fractionDigits: String,
    currencyFractionDigits: Int,
): Long {
    val scale = decimalScale(currencyFractionDigits)
    val normalizedFraction = fractionDigits.take(currencyFractionDigits).padEnd(currencyFractionDigits, '0')
    val whole =
        wholeDigits.ifEmpty { "0" }.toLongOrNull()
            ?: throw StatementImportParseException(Res.string.accounts_import_amount_too_large)
    val fraction = normalizedFraction.toLongOrNull() ?: 0L
    if (whole > (Long.MAX_VALUE - fraction) / scale) throw StatementImportParseException(Res.string.accounts_import_amount_too_large)
    val hundredths = toStoredHundredths((whole * scale) + fraction, currencyFractionDigits)
    return if (negative) -hundredths else hundredths
}

private fun Char.isAmountMark(): Boolean = isDigit() || this == '.' || this == ',' || this in apostropheMarks

/** Swiss-style “1’234.50”: apostrophes may only group thousands, and are dropped once checked. */
private fun withoutApostropheGrouping(
    numeric: String,
    original: String,
): String {
    if (numeric.none { it in apostropheMarks }) return numeric
    if (!apostropheGrouped.matches(numeric)) throw invalidAmount(original, Res.string.accounts_import_amount_separators)
    return numeric.filterNot { it in apostropheMarks }
}

/**
 * A statement amount in the currency's own minor units, as the hundredths Actual stores. A third decimal, which Actual
 * can't keep, rounds to the nearest hundredth.
 */
private fun toStoredHundredths(
    minorUnits: Long,
    currencyFractionDigits: Int,
): Long {
    if (currencyFractionDigits <= STORED_AMOUNT_DIGITS) {
        return storedHundredths(minorUnits, currencyFractionDigits)
            ?: throw StatementImportParseException(Res.string.accounts_import_amount_too_large)
    }
    val extra = decimalScale(currencyFractionDigits - STORED_AMOUNT_DIGITS)
    return (minorUnits + extra / 2) / extra
}

private fun decimalScale(fractionDigits: Int): Long {
    var scale = 1L
    repeat(fractionDigits) { scale *= DECIMAL_BASE }
    return scale
}

internal fun invalidAmount(
    value: String,
    message: StringResource = Res.string.accounts_import_amount_unreadable,
) = StatementImportParseException(message, value.take(PARSE_ERROR_EXCERPT_LENGTH))

private val apostropheMarks = setOf('\'', '’')
private val apostropheGrouped = Regex("""^\d{1,3}(?:['’]\d{3})+(?:[.,]\d+)?$""")
