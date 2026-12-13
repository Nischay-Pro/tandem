package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private data class BudgetNumberFormatKey(
    val locale: Locale,
    val fractionDigits: Int,
)

private val budgetNumberFormats =
    object : ThreadLocal<MutableMap<BudgetNumberFormatKey, NumberFormat>>() {
        override fun initialValue(): MutableMap<BudgetNumberFormatKey, NumberFormat> = mutableMapOf()
    }

internal actual fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (displaySettings == null) {
        val locale = Locale.getDefault()
        val currency = runCatching { Currency.getInstance(locale) }.getOrNull()
        val fractionDigits = currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
        return currencyFormat(locale, currency, fractionDigits)
            .format(BigDecimal.valueOf(roundForDisplay(minorUnits, fractionDigits)).movePointLeft(STORED_AMOUNT_DIGITS))
    }

    val fractionDigits = displaySettings.currencyFractionDigits
    val shown = roundForDisplay(minorUnits, if (displaySettings.hideFraction) 0 else fractionDigits)
    val amount = formatBudgetNumber(BigDecimal.valueOf(shown).abs(), displaySettings, fractionDigits)
    val symbol = displaySettings.currencySymbol
    val separator = if (displaySettings.currencySpaceBetweenAmountAndSymbol) "\u202F" else ""
    val formatted =
        if (displaySettings.currencySymbolPosition == "after") {
            "$amount$separator$symbol"
        } else {
            "$symbol$separator$amount"
        }
    return if (shown < 0) "-$formatted" else formatted
}

internal actual fun platformFormatReportCurrency(
    minorUnits: Long,
    currencyCode: String?,
    fractionDigits: Int?,
): String {
    val locale = Locale.getDefault()
    val currency = currencyCode?.let { runCatching { Currency.getInstance(it) }.getOrNull() }
    val digits = fractionDigits ?: currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
    return currencyFormat(locale, currency, digits)
        .format(BigDecimal.valueOf(roundForDisplay(minorUnits, digits)).movePointLeft(STORED_AMOUNT_DIGITS))
}

private fun currencyFormat(
    locale: Locale,
    currency: Currency?,
    digits: Int,
): NumberFormat =
    cachedFormat(FormatKey("currency", locale, detail = currency?.currencyCode, digits = digits)) {
        NumberFormat.getCurrencyInstance(locale).apply {
            if (currency != null) this.currency = currency
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
    }

internal actual fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String =
    formatBudgetNumber(minorUnits, displaySettings, typedAmountDigits(displaySettings.currencyFractionDigits()), hideFraction = false)

internal actual fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val locale = numberLocale(displaySettings)
    val symbols = DecimalFormatSymbols.getInstance(locale)
    val secondaryGroupingSize = if (displaySettings?.numberFormat == "comma-dot-in") 2 else 3
    val digits = typedAmountDigits(displaySettings.currencyFractionDigits())
    return parseStrictMinorUnits(
        value = value,
        fractionDigits = digits,
        separators =
            DecimalSeparators(
                decimal = symbols.decimalSeparator,
                grouping = symbols.groupingSeparator,
                secondaryGroupingSize = secondaryGroupingSize,
            ),
    )?.let { storedHundredths(it, digits) }
}

private fun formatBudgetNumber(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return formatBudgetNumber(BigDecimal.valueOf(roundForDisplay(minorUnits, visibleDigits)), displaySettings, fractionDigits, hideFraction)
}

private fun formatBudgetNumber(
    minorUnits: BigDecimal,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return budgetNumberFormat(displaySettings, visibleDigits)
        .format(minorUnits.movePointLeft(STORED_AMOUNT_DIGITS))
}

private fun budgetNumberFormat(
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
): NumberFormat {
    val locale = numberLocale(displaySettings)
    val key = BudgetNumberFormatKey(locale, fractionDigits)
    val cache = requireNotNull(budgetNumberFormats.get())
    return cache.getOrPut(key) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }
}

private fun numberLocale(displaySettings: BudgetDisplaySettings?): Locale =
    when (displaySettings?.numberFormat) {
        "comma-dot" -> Locale.US
        "dot-comma" -> Locale.GERMANY
        "space-comma" -> Locale.FRANCE
        "apostrophe-dot" -> Locale.forLanguageTag("de-CH")
        "comma-dot-in" -> Locale.forLanguageTag("en-IN")
        else -> Locale.getDefault()
    }

private fun BudgetDisplaySettings?.currencyFractionDigits(): Int {
    if (this != null) return this.currencyFractionDigits
    val currency =
        runCatching { Currency.getInstance(Locale.getDefault()) }.getOrNull()
    return currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
}
