package app.tandemforactual.data.actual

import app.tandemforactual.data.store.BudgetDisplaySettings

internal data class ActualCurrency(
    val symbol: String,
    val decimalPlaces: Int,
    val numberFormat: String,
    val symbolFirst: Boolean,
)

/** Display metadata from Actual's MIT-licensed `currencies.ts`, the same in 26.11.0 and 26.12.0. */
internal val ACTUAL_CURRENCIES: Map<String, ActualCurrency> =
    mapOf(
        "AED" to ActualCurrency("د.إ", 2, "comma-dot", false),
        "ARS" to ActualCurrency("Arg$", 2, "dot-comma", true),
        "AUD" to ActualCurrency("A$", 2, "comma-dot", true),
        "BDT" to ActualCurrency("৳", 2, "comma-dot-in", true),
        "BHD" to ActualCurrency("BD", 3, "comma-dot", false),
        "BRL" to ActualCurrency("R$", 2, "dot-comma", true),
        "BYN" to ActualCurrency("Br", 2, "space-comma", false),
        "CAD" to ActualCurrency("CA$", 2, "comma-dot", true),
        "CHF" to ActualCurrency("CHF", 2, "apostrophe-dot", true),
        "CLP" to ActualCurrency("CLP$", 0, "dot-comma", true),
        "CNY" to ActualCurrency("¥", 2, "comma-dot", true),
        "COP" to ActualCurrency("Col$", 2, "dot-comma", true),
        "CRC" to ActualCurrency("₡", 2, "space-comma", true),
        "CZK" to ActualCurrency("Kč", 2, "space-comma", false),
        "DKK" to ActualCurrency("kr", 2, "dot-comma", false),
        "DOP" to ActualCurrency("RD$", 2, "comma-dot", true),
        "EGP" to ActualCurrency("ج.م", 2, "comma-dot", false),
        "EUR" to ActualCurrency("€", 2, "dot-comma", false),
        "GBP" to ActualCurrency("£", 2, "comma-dot", true),
        "GTQ" to ActualCurrency("Q", 2, "comma-dot", true),
        "HKD" to ActualCurrency("HK$", 2, "comma-dot", true),
        "HUF" to ActualCurrency("Ft", 2, "space-comma", false),
        "IDR" to ActualCurrency("Rp", 2, "dot-comma", true),
        "ILS" to ActualCurrency("₪", 2, "comma-dot", true),
        "INR" to ActualCurrency("₹", 2, "comma-dot-in", true),
        "IRR" to ActualCurrency("﷼", 0, "comma-dot", false),
        "JMD" to ActualCurrency("J$", 2, "comma-dot", true),
        "JOD" to ActualCurrency("JD", 3, "comma-dot", false),
        "JPY" to ActualCurrency("¥", 0, "comma-dot", true),
        "KRW" to ActualCurrency("₩", 0, "comma-dot", true),
        "KWD" to ActualCurrency("KD", 3, "comma-dot", false),
        "LKR" to ActualCurrency("Rs.", 2, "comma-dot", true),
        "MDL" to ActualCurrency("L", 2, "dot-comma", false),
        "MKD" to ActualCurrency("ден", 2, "dot-comma", false),
        "MXN" to ActualCurrency("$", 2, "comma-dot", true),
        "MYR" to ActualCurrency("RM", 2, "comma-dot", true),
        "NOK" to ActualCurrency("kr", 2, "space-comma", false),
        "NZD" to ActualCurrency("NZ$", 2, "comma-dot", true),
        "OMR" to ActualCurrency("ر.ع.", 3, "comma-dot", false),
        "PEN" to ActualCurrency("S/", 2, "comma-dot", true),
        "PHP" to ActualCurrency("₱", 2, "comma-dot", true),
        "PKR" to ActualCurrency("Rs.", 2, "comma-dot", true),
        "PLN" to ActualCurrency("zł", 2, "space-comma", false),
        "QAR" to ActualCurrency("ر.ق", 2, "comma-dot", false),
        "RON" to ActualCurrency("lei", 2, "dot-comma", false),
        "RSD" to ActualCurrency("дин", 2, "dot-comma", false),
        "RUB" to ActualCurrency("₽", 2, "space-comma", false),
        "SAR" to ActualCurrency("ر.س", 2, "comma-dot", false),
        "SEK" to ActualCurrency("kr", 2, "space-comma", false),
        "SGD" to ActualCurrency("S$", 2, "comma-dot", true),
        "THB" to ActualCurrency("฿", 2, "comma-dot", true),
        "TND" to ActualCurrency("DT", 3, "comma-dot", false),
        "TRY" to ActualCurrency("₺", 2, "dot-comma", true),
        "TWD" to ActualCurrency("NT$", 2, "comma-dot", true),
        "TZS" to ActualCurrency("TSh", 2, "comma-dot", true),
        "UAH" to ActualCurrency("₴", 2, "space-comma", false),
        "USD" to ActualCurrency("$", 2, "comma-dot", true),
        "UYU" to ActualCurrency("\$U", 2, "dot-comma", true),
        "UZS" to ActualCurrency("UZS", 2, "space-comma", false),
        "VND" to ActualCurrency("₫", 0, "dot-comma", false),
        "ZAR" to ActualCurrency("R", 2, "space-comma", true),
    )

/** Actual's "None" currency: no symbol, two decimals and comma-dot, used when the budget names no known currency. */
internal val NO_ACTUAL_CURRENCY = ActualCurrency("", 2, "comma-dot", true)

/**
 * These settings for an amount kept in [code], such as a foreign account's balance: the budget's number format with the symbol,
 * decimals and placement Actual's currency setting picks for that currency, or the code itself spaced before the amount.
 */
fun BudgetDisplaySettings?.forCurrency(code: String): BudgetDisplaySettings {
    val budget = this ?: budgetDisplaySettings(emptyMap())
    if (code == budget.currencyCode) return budget
    val currency = ACTUAL_CURRENCIES[code] ?: NO_ACTUAL_CURRENCY.copy(symbol = code)
    return budget.copy(
        currencyCode = code,
        currencySymbol = currency.symbol,
        currencyFractionDigits = currency.decimalPlaces,
        currencySymbolPosition = if (currency.symbolFirst) "before" else "after",
        currencySpaceBetweenAmountAndSymbol = !currency.symbolFirst || currency.symbol == code,
    )
}
