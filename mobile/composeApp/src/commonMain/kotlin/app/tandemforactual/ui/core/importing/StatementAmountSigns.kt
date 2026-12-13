package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_amount_conflicting_signs

private fun Char?.isMinusSign(): Boolean = this == '-' || this == '−'

/** Whether the amount is negative, and its text without currency, sign or debit/credit markers. */
internal fun signedAmountText(trimmed: String): Pair<Boolean, String> {
    val currencyFree = stripCurrencyMarkers(trimmed)
    val parenthesized = currencyFree.startsWith('(') && currencyFree.endsWith(')')
    var unsigned = currencyFree.removeSurrounding("(", ")").trim()
    val markerMatch = debitCreditMarker.find(unsigned)
    val trailingMarker = markerMatch?.groupValues?.getOrNull(1)?.uppercase()
    if (markerMatch != null) unsigned = unsigned.dropLast(markerMatch.value.length).trim()
    val trailingMinus = unsigned.lastOrNull().isMinusSign()
    if (trailingMinus) unsigned = unsigned.dropLast(1).trim()
    val leadingMinus = unsigned.firstOrNull().isMinusSign()
    if (leadingMinus) unsigned = unsigned.drop(1).trim()
    val leadingPlus = unsigned.startsWith('+')
    if (leadingPlus) unsigned = unsigned.drop(1).trim()
    val markedNegative = parenthesized || trailingMinus || leadingMinus
    val markedPositive = trailingMarker == "CR" || leadingPlus
    if (markedPositive && markedNegative) {
        throw StatementImportParseException(Res.string.accounts_import_amount_conflicting_signs)
    }
    return (markedNegative || trailingMarker == "DR") to unsigned
}

private val debitCreditMarker = Regex("(?i)\\s*(DR|CR)\\.?$")
private val currencyCodes =
    Regex(
        "(?i)\\b(?:USD|CAD|EUR|GBP|INR|AUD|NZD|JPY|CHF|SGD|HKD|BRL|MXN|SEK|NOK|DKK|PLN|CZK|HUF|ZAR|CNY|KRW|TRY|ILS|THB|PHP|" +
            "IDR|MYR|ARS|CLP|COP)\\b",
    )
private val currencyWords = Regex("""(?i)R\$|kr\.?|zł|Kč|Fr\.""")
private val currencySymbols = setOf('$', '€', '£', '₹', '¥', '₩', '₺', '₽', '₱', '₪', '₫', '฿', '₦', '₴')

private fun stripCurrencyMarkers(value: String): String =
    currencyWords
        .replace(currencyCodes.replace(value, ""), "")
        .filterNot { it in currencySymbols }
        .trim()
