package app.tandemforactual.data.planning

/** How many decimals [currency] is counted in, per ISO 4217; two for a code Tandem doesn't know. */
fun currencyMinorDigits(currency: String): Int =
    when (currency.trim().uppercase()) {
        in ZERO_DECIMAL_CURRENCIES -> 0
        in THREE_DECIMAL_CURRENCIES -> 3
        in FOUR_DECIMAL_CURRENCIES -> 4
        else -> 2
    }

/** [text] as a rate in plain digits with a dot, rounded to ten significant digits, or null unless it's a number above zero. */
fun exchangeRate(text: String): String? {
    val decimal = parseDecimal(text) ?: return null
    return rounded(decimal.digits, decimal.digits.length - decimal.scale)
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
    if (foreignMinor <= 0 || chargedMinor <= 0 || foreignMinor > Long.MAX_VALUE / 10) return null
    val whole = (chargedMinor / foreignMinor).toString()
    val digits = StringBuilder(whole)
    var remainder = chargedMinor % foreignMinor
    var significant = whole.trimStart('0').length
    while (significant <= RATE_DIGITS && remainder != 0L) {
        remainder *= 10
        digits.append(remainder / foreignMinor)
        remainder %= foreignMinor
        if (significant > 0 || digits.last() != '0') significant++
    }
    val text = digits.toString()
    val leading = text.length - text.trimStart('0').length
    return rounded(text.substring(leading), whole.length - leading + foreignDigits - chargedDigits)
}

/**
 * An amount in another currency kept in a transaction's notes: [amountMinor] of [currency] at [rate] [accountCurrency]
 * each, and the foreign transaction fee the card added: [feeMinor] hundredths of [accountCurrency], named [feeLabel].
 */
data class ForeignAmountNote(
    val currency: String,
    val amountMinor: Long,
    val rate: String,
    val accountCurrency: String,
    val feeMinor: Long = 0L,
    val feeLabel: String = "",
) {
    /**
     * Like "[FX EUR 42.50 @ 1.0853 USD]", or "[FX EUR 42.50 @ 1.0853 USD + 1.38 Foreign transaction fee · 3%]" with a
     * fee: readable, and read back by [parseForeignAmountNote].
     */
    fun text(): String {
        val base = "[FX $currency ${minorText(amountMinor, currencyMinorDigits(currency))} @ $rate $accountCurrency"
        if (feeMinor <= 0) return "$base]"
        val fee = "$base + ${minorText(feeMinor, FEE_DIGITS)}"
        val label = foreignFeeLabel(feeLabel)
        return if (label.isEmpty()) "$fee]" else "$fee $label]"
    }
}

/** [label] as it can be kept in notes: on one line, without brackets that would end the foreign amount. */
fun foreignFeeLabel(label: String): String =
    label
        .replace('[', '(')
        .replace(']', ')')
        .replace(WHITESPACE, " ")
        .trim()

/** The last foreign amount kept in [notes], or null when there is none Tandem can read. */
fun parseForeignAmountNote(notes: String): ForeignAmountNote? {
    val match = FOREIGN_AMOUNT_NOTE.findAll(notes).lastOrNull() ?: return null
    val (currency, amount, rateText, accountCurrency, feeText, label) = match.destructured
    val minor = minorFromText(amount, currencyMinorDigits(currency)) ?: return null
    val rate = exchangeRate(rateText) ?: return null
    val fee = if (feeText.isEmpty()) 0L else minorFromText(feeText, FEE_DIGITS) ?: return null
    return ForeignAmountNote(currency, minor, rate, accountCurrency, fee, label.trim())
}

/** [notes] without any foreign amount, as the person wrote them. */
fun notesWithoutForeignAmount(notes: String): String = FOREIGN_AMOUNT_NOTE.replace(notes, "")

/** [notes] with [note] as their only foreign amount, at the end after a space; null takes it out. */
fun notesWithForeignAmount(
    notes: String,
    note: ForeignAmountNote?,
): String {
    val rest = notesWithoutForeignAmount(notes)
    return when {
        note == null -> rest
        rest.isEmpty() -> note.text()
        else -> "$rest ${note.text()}"
    }
}

/** [notes] with each foreign amount shown as [hidden], for when amounts are hidden. */
fun notesWithForeignAmountHidden(
    notes: String,
    hidden: String,
): String =
    FOREIGN_AMOUNT_NOTE.replace(notes) { match ->
        val (currency, _, rate, accountCurrency, fee, label) = match.destructured
        val feePart = if (fee.isEmpty()) "" else listOf(" +", hidden, label.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        "${match.value.substringBefore('[')}[FX $currency $hidden @ $rate $accountCurrency$feePart]"
    }

private const val RATE_DIGITS = 10
private const val MAX_DIGITS = 40

private val ZERO_DECIMAL_CURRENCIES =
    setOf("BIF", "CLP", "DJF", "GNF", "ISK", "JPY", "KMF", "KRW", "PYG", "RWF", "UGX", "UYI", "VND", "VUV", "XAF", "XOF", "XPF")
private val THREE_DECIMAL_CURRENCIES = setOf("BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND")
private val FOUR_DECIMAL_CURRENCIES = setOf("CLF", "UYW")
private val DECIMAL = Regex("^(\\d*)(?:\\.(\\d*))?(?:[eE]([+-]?\\d{1,2}))?$")
private const val FEE_DIGITS = 2
private val WHITESPACE = Regex("\\s+")
private val FOREIGN_AMOUNT_NOTE =
    Regex(" ?\\[FX ([A-Z]{3}) (\\d+(?:\\.\\d+)?) @ (\\d+(?:\\.\\d+)?) ([A-Z]{3})(?: \\+ (\\d+(?:\\.\\d+)?)(?: ([^\\[\\]\\n]*))?)?\\]")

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
            result[i + j + 1] = sum % 10
            result[i + j] += sum / 10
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

private fun minorText(
    amountMinor: Long,
    digits: Int,
): String {
    val text = amountMinor.toString().padStart(digits + 1, '0')
    return if (digits == 0) text else "${text.dropLast(digits)}.${text.takeLast(digits)}"
}

private fun minorFromText(
    text: String,
    digits: Int,
): Long? {
    val fraction = text.substringAfter('.', "")
    if (fraction.length > digits) return null
    return (text.substringBefore('.') + fraction.padEnd(digits, '0')).toLongOrNull()
}
