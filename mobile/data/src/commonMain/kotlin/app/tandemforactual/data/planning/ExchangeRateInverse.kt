package app.tandemforactual.data.planning

/** Exact decimal reciprocal (`1 / text`), rounded to ten significant digits, using arbitrary-precision string division. */
fun invertExchangeRate(text: String): String? {
    val decimal = parseDecimal(text) ?: return null
    val trimmedDigits = decimal.digits.trimEnd('0')
    if (trimmedDigits.isEmpty()) return null
    val trailingZeros = decimal.digits.length - trimmedDigits.length
    val adjustedScale = decimal.scale - trailingZeros
    val divisor = trimmedDigits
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
            out[ia] = ('0' + (da + DECIMAL_BASE - db))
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
