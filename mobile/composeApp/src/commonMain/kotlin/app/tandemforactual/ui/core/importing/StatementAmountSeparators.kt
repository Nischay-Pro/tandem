package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.THOUSANDS_GROUP_SIZE
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_amount_ambiguous
import app.tandemforactual.ui.generated.resources.accounts_import_amount_decimals
import app.tandemforactual.ui.generated.resources.accounts_import_amount_separators

/** The decimal mark in [numeric], or null when every mark groups thousands. */
internal fun decimalSeparatorOf(
    numeric: String,
    currencyFractionDigits: Int,
    numberFormat: String?,
    original: String,
): Char? {
    val lastSeparator = maxOf(numeric.lastIndexOf('.'), numeric.lastIndexOf(','))
    if (lastSeparator < 0) return null
    val mark = numeric[lastSeparator]
    val fraction = numeric.substring(lastSeparator + 1)
    val separators = numeric.count { it == '.' || it == ',' }
    return when {
        numeric.contains('.') && numeric.contains(',') -> {
            requireFittingFraction(fraction, currencyFractionDigits, original)
            mark
        }

        separators > 1 -> {
            if (!isGroupedInteger(numeric)) throw invalidAmount(original, Res.string.accounts_import_amount_separators)
            null
        }

        fraction.length == THOUSANDS_GROUP_SIZE -> {
            threeDigitGroupOrDecimal(numeric, mark, currencyFractionDigits, numberFormat, original)
        }

        else -> {
            requireFittingFraction(fraction, currencyFractionDigits, original)
            mark
        }
    }
}

private fun requireFittingFraction(
    fraction: String,
    currencyFractionDigits: Int,
    original: String,
) {
    if (!fitsFraction(fraction, currencyFractionDigits)) throw invalidAmount(original, Res.string.accounts_import_amount_decimals)
}

/** A fraction the currency can hold, allowing zeros past its own decimals such as “1500.00” for yen. */
private fun fitsFraction(
    fraction: String,
    currencyFractionDigits: Int,
): Boolean =
    fraction.length in 1..currencyFractionDigits ||
        (fraction.length in 1..STORED_AMOUNT_DIGITS && fraction.drop(currencyFractionDigits).all { it == '0' })

/**
 * “1,234” or “1.234”: three decimals only for a currency that has them, otherwise a thousands group unless it uses the
 * budget's own decimal mark.
 */
private fun threeDigitGroupOrDecimal(
    numeric: String,
    mark: Char,
    currencyFractionDigits: Int,
    numberFormat: String?,
    original: String,
): Char? =
    if (currencyFractionDigits >= THOUSANDS_GROUP_SIZE) {
        threeDecimalMark(numeric, mark, numberFormat, original)
    } else {
        thousandsGroupMark(numeric, mark, numberFormat, original)
    }

private fun threeDecimalMark(
    numeric: String,
    mark: Char,
    numberFormat: String?,
    original: String,
): Char =
    when {
        mark == groupingSeparatorFor(numberFormat) && isGroupedInteger(numeric) -> {
            throw invalidAmount(original, Res.string.accounts_import_amount_ambiguous)
        }

        mark == decimalSeparatorFor(numberFormat) -> {
            mark
        }

        else -> {
            throw invalidAmount(original, Res.string.accounts_import_amount_separators)
        }
    }

private fun thousandsGroupMark(
    numeric: String,
    mark: Char,
    numberFormat: String?,
    original: String,
): Char? {
    val budgetDecimal = decimalSeparatorFor(numberFormat)
    return when {
        budgetDecimal == null || mark == budgetDecimal -> throw invalidAmount(original, Res.string.accounts_import_amount_decimals)
        isGroupedInteger(numeric) -> null
        else -> throw invalidAmount(original, Res.string.accounts_import_amount_separators)
    }
}

private fun decimalSeparatorFor(numberFormat: String?): Char? =
    when (numberFormat) {
        COMMA_DOT_NUMBER_FORMAT, COMMA_DOT_IN_NUMBER_FORMAT, APOSTROPHE_DOT_NUMBER_FORMAT -> '.'
        DOT_COMMA_NUMBER_FORMAT, SPACE_COMMA_NUMBER_FORMAT -> ','
        else -> null
    }

private fun groupingSeparatorFor(numberFormat: String?): Char? =
    when (numberFormat) {
        COMMA_DOT_NUMBER_FORMAT, COMMA_DOT_IN_NUMBER_FORMAT -> ','
        DOT_COMMA_NUMBER_FORMAT -> '.'
        else -> null
    }

private fun isGroupedInteger(value: String): Boolean {
    val separator = value.firstOrNull { it == '.' || it == ',' } ?: return true
    val groups = value.split(separator)
    return groups.size > 1 &&
        groups.first().length in 1..THOUSANDS_GROUP_SIZE &&
        groups.drop(1).all { it.length == THOUSANDS_GROUP_SIZE && it.all(Char::isDigit) }
}
