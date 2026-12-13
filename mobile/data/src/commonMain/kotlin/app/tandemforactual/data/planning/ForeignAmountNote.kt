package app.tandemforactual.data.planning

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
    val currency = match.part("currency")
    val feeText = match.part("fee")
    val minor = minorFromText(match.part("amount"), currencyMinorDigits(currency))
    val rate = exchangeRate(match.part("rate"))
    val fee = if (feeText.isEmpty()) 0L else minorFromText(feeText, FEE_DIGITS)
    return if (minor == null || rate == null || fee == null) {
        null
    } else {
        ForeignAmountNote(currency, minor, rate, match.part("account"), fee, match.part("label").trim())
    }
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
        val feePart =
            if (match.part("fee").isEmpty()) {
                ""
            } else {
                listOf(" +", hidden, match.part("label").trim()).filter { it.isNotEmpty() }.joinToString(" ")
            }
        val prefix = match.value.substringBefore('[')
        "$prefix[FX ${match.part("currency")} $hidden @ ${match.part("rate")} ${match.part("account")}$feePart]"
    }

private const val FEE_DIGITS = 2
private val WHITESPACE = Regex("\\s+")
private val FOREIGN_AMOUNT_NOTE =
    Regex(
        """ ?\[FX (?<currency>[A-Z]{3}) (?<amount>\d+(?:\.\d+)?) @ (?<rate>\d+(?:\.\d+)?) (?<account>[A-Z]{3})""" +
            """(?: \+ (?<fee>\d+(?:\.\d+)?)(?: (?<label>[^\[\]\n]*))?)?\]""",
    )

/** The text of the group called [name], empty when it took no part in the match. */
private fun MatchResult.part(name: String): String = groups[name]?.value.orEmpty()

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
