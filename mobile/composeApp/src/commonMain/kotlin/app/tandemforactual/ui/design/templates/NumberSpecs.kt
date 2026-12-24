package app.tandemforactual.ui.design.templates

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AFTER_AMOUNT_SYMBOL_POSITION
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MAX_PERCENT_DIGITS
import app.tandemforactual.ui.core.MAX_PLAN_WHOLE_UNITS
import app.tandemforactual.ui.core.NARROW_NO_BREAK_SPACE
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.typedAmountDigits

private const val PERCENT_SIGN = "%"
private const val DECIMAL_INTEGER_DIGITS = 9

/**
 * An amount in the budget's currency, typed with the currency's own decimals but never more than the hundredths Actual stores.
 * Its text is the plain amount in whole units ("1500", "7.5"); read it with toHundredths() and show stored hundredths
 * with hundredthsText(), whatever the currency.
 */
internal fun budgetMoneySpec(
    settings: BudgetDisplaySettings?,
    negative: Boolean = false,
    withSymbol: Boolean = false,
): NumberFieldSpec {
    val spec = moneySpec(typedAmountDigits(settings?.currencyFractionDigits ?: STORED_AMOUNT_DIGITS), negative)
    val symbol = settings?.currencySymbol?.takeIf { withSymbol && it.isNotBlank() } ?: return spec
    val gap = if (settings.currencySpaceBetweenAmountAndSymbol) NARROW_NO_BREAK_SPACE else ""
    return if (settings.currencySymbolPosition == AFTER_AMOUNT_SYMBOL_POSITION) {
        moneySpec(spec.fractionDigits, negative, unit = symbol)
    } else {
        moneySpec(spec.fractionDigits, negative, prefix = "$symbol$gap")
    }
}

/** A plain decimal such as an exchange rate or a quantity, with up to [fractionDigits] decimals and [integerDigits] before them. */
internal fun decimalSpec(
    fractionDigits: Int,
    integerDigits: Int = DECIMAL_INTEGER_DIGITS,
): NumberFieldSpec = NumberFieldSpec(NumberKind.DECIMAL, fractionDigits, integerDigits)

/** Every amount field is built here, so how amounts are typed (cents first or whole units first) is chosen in one place. */
private fun moneySpec(
    fractionDigits: Int,
    negative: Boolean = false,
    largestUnits: Long? = null,
    unit: String? = null,
    prefix: String? = null,
): NumberFieldSpec =
    NumberFieldSpec(NumberKind.MONEY, fractionDigits, negative = negative, unit = unit, largestUnits = largestUnits, prefix = prefix)

/** A percentage with up to two decimals, 5 being 5 %, and nothing above [largest]; with [negative] it may also be below zero. */
internal fun percentSpec(
    largest: Int = 100,
    negative: Boolean = false,
): NumberFieldSpec =
    NumberFieldSpec(
        NumberKind.PERCENT,
        STORED_AMOUNT_DIGITS,
        MAX_PERCENT_DIGITS,
        negative = negative,
        unit = PERCENT_SIGN,
        largestUnits = largest.toLong() * BASIS_POINTS_PER_PERCENT,
    )

/** A whole percentage such as a share, 1 to [largest], with no decimal key. */
internal fun wholePercentSpec(largest: Int = 100): NumberFieldSpec =
    NumberFieldSpec(NumberKind.PERCENT, 0, MAX_PERCENT_DIGITS, unit = PERCENT_SIGN, largestUnits = largest.toLong())

/** A whole number such as an age, a year or a count, of at most [digits] digits, never grouped. */
internal fun wholeSpec(digits: Int): NumberFieldSpec = NumberFieldSpec(NumberKind.WHOLE, 0, digits, grouped = false)

/** An amount kept in hundredths whatever the currency, as plans keep theirs, of at most [largestWhole] whole units. */
internal fun planMoneySpec(largestWhole: Long = MAX_PLAN_WHOLE_UNITS): NumberFieldSpec =
    moneySpec(STORED_AMOUNT_DIGITS, largestUnits = largestWhole * HUNDREDTHS_PER_UNIT)
