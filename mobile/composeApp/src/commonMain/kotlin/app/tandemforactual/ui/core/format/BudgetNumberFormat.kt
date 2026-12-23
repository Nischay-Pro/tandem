package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AFTER_AMOUNT_SYMBOL_POSITION
import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.DECIMAL_BASE
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.NARROW_NO_BREAK_SPACE
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS

private const val INDIAN_GROUPING_SIZE = 2

/** The marks Actual's `getNumberFormat` writes for [numberFormat]; anything else is its default, comma-dot. */
internal fun budgetSeparators(numberFormat: String?): DecimalSeparators =
    when (numberFormat) {
        DOT_COMMA_NUMBER_FORMAT -> DecimalSeparators(decimal = ',', grouping = '.')
        SPACE_COMMA_NUMBER_FORMAT -> DecimalSeparators(decimal = ',', grouping = NARROW_NO_BREAK_SPACE.first())
        APOSTROPHE_DOT_NUMBER_FORMAT -> DecimalSeparators(decimal = '.', grouping = '’')
        COMMA_DOT_IN_NUMBER_FORMAT -> DecimalSeparators(decimal = '.', grouping = ',', secondaryGroupingSize = INDIAN_GROUPING_SIZE)
        else -> DecimalSeparators(decimal = '.', grouping = ',')
    }

/** The decimals Actual's `financial` format shows: none when the budget hides fractions, else the currency's. */
internal fun BudgetDisplaySettings.visibleDecimals(): Int = if (hideFraction) 0 else currencyFractionDigits

/** Stored [hundredths] in the units typed with [typedDigits] decimals, rounded: ¥1,500 is 1500 when yen have no decimals. */
internal fun typedUnits(
    hundredths: Long,
    typedDigits: Int,
): Long {
    var value = roundForDisplay(hundredths, typedDigits)
    repeat(STORED_AMOUNT_DIGITS - typedDigits) { value /= DECIMAL_BASE }
    return value
}

/** [hundredths], already rounded to [decimals], grouped and marked with [separators]; zero never gets a minus sign. */
internal fun formatGroupedNumber(
    hundredths: Long,
    decimals: Int,
    separators: DecimalSeparators,
): String {
    val digits = hundredths.toString().removePrefix("-").padStart(STORED_AMOUNT_DIGITS + 1, '0')
    val whole = groupDigits(digits.dropLast(STORED_AMOUNT_DIGITS), separators)
    val fraction = digits.takeLast(STORED_AMOUNT_DIGITS).padEnd(decimals, '0').take(decimals)
    val number = if (decimals > 0) "$whole${separators.decimal}$fraction" else whole
    return if (hundredths < 0) "-$number" else number
}

internal fun groupDigits(
    whole: String,
    separators: DecimalSeparators,
): String {
    if (whole.length <= separators.primaryGroupingSize) return whole
    val leading =
        whole
            .dropLast(separators.primaryGroupingSize)
            .reversed()
            .chunked(separators.secondaryGroupingSize)
            .map(String::reversed)
            .reversed()
    return (leading + whole.takeLast(separators.primaryGroupingSize)).joinToString(separators.grouping.toString())
}

/**
 * [minorUnits] as Actual's `useFormat` writes a `financial` amount: rounded half away from zero to [decimals], in the budget's
 * number format, with its currency symbol before or after and the narrow space when set. A budget with no currency shows no symbol.
 */
internal fun formatBudgetMoney(
    minorUnits: Long,
    settings: BudgetDisplaySettings,
    decimals: Int = settings.visibleDecimals(),
): String {
    val number = formatGroupedNumber(roundForDisplay(minorUnits, decimals), decimals, budgetSeparators(settings.numberFormat))
    val symbol = settings.currencySymbol
    if (symbol.isEmpty()) return number
    val unsigned = number.removePrefix("-")
    val sign = number.dropLast(unsigned.length)
    val space = if (settings.currencySpaceBetweenAmountAndSymbol) NARROW_NO_BREAK_SPACE else ""
    return if (settings.currencySymbolPosition == AFTER_AMOUNT_SYMBOL_POSITION) {
        "$sign$unsigned$space$symbol"
    } else {
        "$sign$symbol$space$unsigned"
    }
}

/** The number marks fields are typed and shown in: the budget's, else the device's when no budget is open. */
internal fun BudgetDisplaySettings?.numberSeparators(): DecimalSeparators =
    this?.let { budgetSeparators(it.numberFormat) } ?: platformDeviceSeparators()
