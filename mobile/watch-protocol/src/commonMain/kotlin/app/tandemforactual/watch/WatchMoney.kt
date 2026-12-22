package app.tandemforactual.watch

import kotlin.math.abs

const val HIDDEN_AMOUNT = "•••"

/** Actual stores every amount in hundredths of the currency unit, whatever decimals the currency shows. */
const val HUNDREDTHS_PER_UNIT = 100L

/**
 * [minor] in hundredths as the phone writes it: rounded half away from zero, grouped like the budget's number format, with its
 * symbol before or after and the narrow space when set. Negative amounts get a minus sign.
 */
fun WatchMoneyFormat.format(minor: Long): String {
    val digits = fractionDigits.coerceIn(0, 2)
    val step =
        when (digits) {
            0 -> HUNDREDTHS_PER_UNIT
            1 -> 10L
            else -> 1L
        }
    val magnitude = if (minor == Long.MIN_VALUE) Long.MAX_VALUE else abs(minor)
    val rounded = if (magnitude > Long.MAX_VALUE - step) magnitude / step * step else (magnitude + step / 2) / step * step
    val number = grouped((rounded / HUNDREDTHS_PER_UNIT).toString()) + fraction(rounded % HUNDREDTHS_PER_UNIT, digits)
    val gap = if (space) NARROW_NO_BREAK_SPACE else ""
    val amount =
        when {
            symbol.isEmpty() -> number
            symbolAfter -> number + gap + symbol
            else -> symbol + gap + number
        }
    return if (minor < 0 && rounded != 0L) "−$amount" else amount
}

private const val NARROW_NO_BREAK_SPACE = "\u202F"

private const val PRIMARY_GROUP = 3

private fun WatchMoneyFormat.grouped(whole: String): String {
    if (whole.length <= PRIMARY_GROUP) return whole
    val leading =
        whole
            .dropLast(PRIMARY_GROUP)
            .reversed()
            .chunked(secondaryGroup.coerceAtLeast(1))
            .map(String::reversed)
            .reversed()
    return (leading + whole.takeLast(PRIMARY_GROUP)).joinToString(group)
}

private fun WatchMoneyFormat.fraction(
    hundredths: Long,
    digits: Int,
): String = if (digits == 0) "" else decimal + hundredths.toString().padStart(2, '0').take(digits)

/** The amount, or [HIDDEN_AMOUNT] when the summary may not show amounts or it's unknown. */
fun WatchSummary.money(minor: Long?): String = if (!amountsShown || minor == null) HIDDEN_AMOUNT else money.format(minor)
