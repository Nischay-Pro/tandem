@file:Suppress("MagicNumber", "TooManyFunctions")

package app.tandemforactual.data.planning

/** How many decimals [currency] is counted in, per ISO 4217; two for a code Tandem doesn't know. */
fun currencyMinorDigits(currency: String): Int = MINOR_DIGITS[currency.trim().uppercase()] ?: DEFAULT_MINOR_DIGITS

/** [text] as a rate in plain digits with a dot, rounded to ten significant digits, or null unless it's a number above zero. */
fun exchangeRate(text: String): String? {
    val decimal = parseDecimal(text) ?: return null
    return rounded(decimal.digits, decimal.digits.length - decimal.scale)
}

/** Exact decimal reciprocal (`1 / text`), rounded to ten significant digits, using arbitrary-precision string division. */
fun invertExchangeRate(text: String): String? {
    val decimal = parseDecimal(text) ?: return null
    val trimmedDigits = decimal.digits.trimEnd('0')
    if (trimmedDigits.isEmpty()) return null
    val trailingZeros = decimal.digits.length - trimmedDigits.length
    val adjustedScale = decimal.scale - trailingZeros
    val divisor = trimmedDigits
    // Build decimal expansion of 1 / divisor until we have RATE_DIGITS + 1 significant digits.
    val quotient = StringBuilder()
    var remainder = "1"
    var position = 0
    var firstSigPos: Int? = null
    var sigCount = 0
    while (sigCount <= RATE_DIGITS && remainder != "0") {
        var digit = 0
        while (compareDecimalInts(remainder, divisor) >= 0) {
            remainder = subtractDecimalInts(remainder, divisor)
            digit++
        }
        if (firstSigPos != null || digit > 0) {
            if (firstSigPos == null) firstSigPos = position
            quotient.append(digit)
            sigCount++
        }
        if (remainder != "0") {
            remainder += "0"
            position++
        }
    }
    if (quotient.isEmpty() || firstSigPos == null) return null
    // Value is quotient * 10^(-firstSigPos - (sigCount - 1) + adjustedScale)
    val exponent = 1 - firstSigPos + adjustedScale
    return rounded(quotient.toString(), exponent)
}

private fun compareDecimalInts(
    a: String,
    b: String,
): Int {
    if (a.length != b.length) return a.length.compareTo(b.length)
    return a.compareTo(b)
}

private fun subtractDecimalInts(
    a: String,
    b: String,
): String {
    val out = CharArray(a.length)
    var borrow = 0
    var ia = a.length - 1
    var ib = b.length - 1
    while (ia >= 0) {
        val da = (a[ia] - '0') - borrow
        val db = if (ib >= 0) b[ib] - '0' else 0
        if (da < db) {
            out[ia] = ('0' + (da + 10 - db))
            borrow = 1
        } else {
            out[ia] = ('0' + (da - db))
            borrow = 0
        }
        ia--
        ib--
    }
    return out.concatToString().trimStart('0').ifEmpty { "0" }
}

/**
 * [amountMinor] of a currency counted in [fromDigits] decimals, at [rate] of another currency each, in that currency's
 * minor units with [toDigits] decimals. Halves round away from zero. Null when [rate] isn't a rate or the result doesn't fit.
 */
fun convertAtRate(
    amountMinor: Long,
    fromDigits: Int,
    rate: String,
    toDigits: Int,
): Long? {
    val decimal = parseDecimal(rate) ?: return null
    if (amountMinor == Long.MIN_VALUE) return null
    val product = multiply(kotlin.math.abs(amountMinor).toString(), decimal.digits)
    val magnitude = shifted(product, decimal.scale + fromDigits - toDigits) ?: return null
    return if (amountMinor < 0) -magnitude else magnitude
}

/**
 * The rate that turns [foreignMinor] ([foreignDigits] decimals) into [chargedMinor] ([chargedDigits] decimals), rounded
 * to ten significant digits, or null unless both are above zero.
 */
fun rateFromCharged(
    foreignMinor: Long,
    foreignDigits: Int,
    chargedMinor: Long,
    chargedDigits: Int,
): String? {
    if (foreignMinor <= 0 || chargedMinor <= 0 || foreignMinor > Long.MAX_VALUE / DECIMAL_BASE) return null
    val whole = (chargedMinor / foreignMinor).toString()
    val digits = StringBuilder(whole)
    var remainder = chargedMinor % foreignMinor
    var significant = whole.trimStart('0').length
    while (significant <= RATE_DIGITS && remainder != 0L) {
        remainder *= DECIMAL_BASE
        digits.append(remainder / foreignMinor)
        remainder %= foreignMinor
        if (significant > 0 || digits.last() != '0') significant++
    }
    val text = digits.toString()
    val leading = text.length - text.trimStart('0').length
    return rounded(text.substring(leading), whole.length - leading + foreignDigits - chargedDigits)
}

private const val RATE_DIGITS = 10
private const val MAX_DIGITS = 40

private val ZERO_DECIMAL_CURRENCIES =
    setOf("BIF", "CLP", "DJF", "GNF", "IRR", "ISK", "JPY", "KMF", "KRW", "PYG", "RWF", "UGX", "UYI", "VND", "VUV", "XAF", "XOF", "XPF")
private val THREE_DECIMAL_CURRENCIES = setOf("BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND")
private val FOUR_DECIMAL_CURRENCIES = setOf("CLF", "UYW")
private val MINOR_DIGITS =
    ZERO_DECIMAL_CURRENCIES.associateWith { 0 } + THREE_DECIMAL_CURRENCIES.associateWith { 3 } + FOUR_DECIMAL_CURRENCIES.associateWith { 4 }
private const val DEFAULT_MINOR_DIGITS = 2
private const val DECIMAL_BASE = 10
private val DECIMAL = Regex("""^(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d{1,2}))?$""")

/** A number above zero as its digits, without leading zeros, and how many of them follow the point. */
private class Decimal(
    val digits: String,
    val scale: Int,
)

private fun parseDecimal(text: String): Decimal? {
    val match = DECIMAL.matchEntire(text.trim().replace(',', '.')) ?: return null
    val (whole, fraction, exponent) = match.destructured
    val digits = (whole + fraction).trimStart('0')
    if (digits.isEmpty() || digits.length > MAX_DIGITS) return null
    return Decimal(digits, fraction.length - (exponent.toIntOrNull() ?: 0))
}

/** [digits] with [pointAt] of them before the point, rounded half up to [RATE_DIGITS] significant digits. */
private fun rounded(
    digits: String,
    pointAt: Int,
): String {
    if (digits.length <= RATE_DIGITS) return plainDecimal(digits, pointAt)
    val kept = digits.take(RATE_DIGITS)
    if (digits[RATE_DIGITS] < '5') return plainDecimal(kept, pointAt)
    val up = increment(kept)
    return plainDecimal(up, pointAt + up.length - kept.length)
}

private fun plainDecimal(
    digits: String,
    pointAt: Int,
): String {
    val whole = if (pointAt <= 0) "0" else digits.take(pointAt).padEnd(pointAt, '0')
    val fraction = (if (pointAt < 0) "0".repeat(-pointAt) + digits else digits.drop(pointAt)).trimEnd('0')
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}

private fun increment(digits: String): String {
    val chars = digits.toCharArray()
    var index = chars.lastIndex
    while (index >= 0 && chars[index] == '9') {
        chars[index] = '0'
        index--
    }
    if (index < 0) return "1" + chars.concatToString()
    chars[index] = chars[index] + 1
    return chars.concatToString()
}

private fun multiply(
    left: String,
    right: String,
): String {
    val result = IntArray(left.length + right.length)
    for (i in left.indices.reversed()) {
        for (j in right.indices.reversed()) {
            val sum = result[i + j + 1] + (left[i] - '0') * (right[j] - '0')
            result[i + j + 1] = sum % DECIMAL_BASE
            result[i + j] += sum / DECIMAL_BASE
        }
    }
    return result.joinToString("")
}

/** [digits] divided by ten to the [shift], rounded half up, or null when it doesn't fit. */
private fun shifted(
    digits: String,
    shift: Int,
): Long? {
    val text =
        if (shift <= 0) {
            digits + "0".repeat(-shift)
        } else {
            val kept = digits.dropLast(shift).ifEmpty { "0" }
            if (digits.takeLast(shift).padStart(shift, '0').first() >= '5') increment(kept) else kept
        }
    return text.trimStart('0').ifEmpty { "0" }.toLongOrNull()
}
