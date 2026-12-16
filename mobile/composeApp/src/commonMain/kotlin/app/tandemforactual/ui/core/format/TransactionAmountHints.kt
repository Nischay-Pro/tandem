package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_format_hint
import app.tandemforactual.ui.generated.resources.transactions_amount_too_many_decimals
import app.tandemforactual.ui.generated.resources.transactions_amount_use_comma
import app.tandemforactual.ui.generated.resources.transactions_amount_use_period
import app.tandemforactual.ui.generated.resources.transactions_amount_whole_only

internal fun transactionAmountInputError(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): UiText {
    val fractionDigits = displaySettings?.currencyFractionDigits ?: 2
    val input = value.trim()
    if (fractionDigits == 0 && ('.' in input || ',' in input)) {
        return uiText(Res.string.transactions_amount_whole_only)
    }

    return tooManyDecimalsError(input, fractionDigits, displaySettings?.numberFormat)
        ?: wrongDecimalSeparatorError(input, fractionDigits, displaySettings?.numberFormat)
        ?: uiText(Res.string.transactions_amount_format_hint)
}

private fun budgetDecimalSeparator(numberFormat: String?): Char? =
    when (numberFormat) {
        DOT_COMMA_NUMBER_FORMAT, SPACE_COMMA_NUMBER_FORMAT -> ','
        COMMA_DOT_NUMBER_FORMAT, APOSTROPHE_DOT_NUMBER_FORMAT, COMMA_DOT_IN_NUMBER_FORMAT -> '.'
        else -> null
    }

private fun tooManyDecimalsError(
    input: String,
    fractionDigits: Int,
    numberFormat: String?,
): UiText? {
    val separator = budgetDecimalSeparator(numberFormat) ?: return null
    val fraction = input.substringAfterLast(separator, "")
    if (fraction.length <= fractionDigits || !fraction.all(Char::isDigit)) return null
    return uiText(Res.string.transactions_amount_too_many_decimals, "12$separator${"0".repeat(fractionDigits)}")
}

private fun wrongDecimalSeparatorError(
    input: String,
    fractionDigits: Int,
    numberFormat: String?,
): UiText? {
    val decimalSeparator = budgetDecimalSeparator(numberFormat)
    val wrongDecimalSeparator = decimalSeparator?.let { if (it == '.') ',' else '.' }
    if (wrongDecimalSeparator == null || fractionDigits <= 0 || decimalSeparator in input) return null
    val possibleFraction = input.substringAfterLast(wrongDecimalSeparator, "")
    if (possibleFraction.length !in 1..fractionDigits || !possibleFraction.all(Char::isDigit)) return null
    val example = "12$decimalSeparator${"0".repeat(fractionDigits)}"
    val message = if (decimalSeparator == ',') Res.string.transactions_amount_use_comma else Res.string.transactions_amount_use_period
    return uiText(message, example)
}

internal fun transactionAmountNeedsFormatConfirmation(
    value: String,
    amountMinorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): Boolean =
    normalizeAmountForDisplayComparison(value) !=
        normalizeAmountForDisplayComparison(formatAmount(amountMinorUnits, displaySettings))

private fun normalizeAmountForDisplayComparison(value: String): String =
    buildString(value.length) {
        value.trim().forEach { character ->
            append(
                when {
                    character == '\u00a0' || character == '\u202f' || character == '\u2009' -> ' '
                    character == '\u2018' || character == '\u2019' || character == '\u02bc' -> '\''
                    else -> character
                },
            )
        }
    }
