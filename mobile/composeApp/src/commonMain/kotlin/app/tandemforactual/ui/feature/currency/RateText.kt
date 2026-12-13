package app.tandemforactual.ui.feature.currency

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** A rate as plain digits: at least six decimals and six significant digits, without trailing zeros. */
internal fun formatRate(value: Double): String = plainRate(value, significantDigits = 6)

/** A stored rate for editing, precise enough that saving it again keeps its value. */
internal fun editableRate(value: Double): String = plainRate(value, significantDigits = 12)

/** The typed rate as plain digits with a dot, or null when it isn't a plain decimal number. */
internal fun typedRate(text: String): String? =
    text
        .trim()
        .replace(',', '.')
        .takeIf { PLAIN_DECIMAL.matches(it) }
        ?.removeSuffix(".")

private fun plainRate(
    value: Double,
    significantDigits: Int,
): String {
    val exponent = floor(log10(value)).toInt()
    val decimals = maxOf(6, significantDigits - 1 - exponent).coerceAtMost(17 - exponent).coerceAtLeast(0)
    val digits =
        round(value * 10.0.pow(decimals))
            .toLong()
            .toString()
            .padStart(decimals + 1, '0')
    val fraction = digits.takeLast(decimals).trimEnd('0')
    val whole = digits.dropLast(decimals)
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}

private val PLAIN_DECIMAL = Regex("""^(\d+\.?\d*|\.\d+)$""")
