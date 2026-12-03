package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class CompactCurrencyTest {
    @Test
    fun usDollarsShortenToThousandsMillionsAndBillions() {
        withPhoneLocale(Locale.US) {
            val usd = settings("USD")
            assertEquals("$0", formatCompactReportCurrency(0, usd))
            assertEquals("$250", formatCompactReportCurrency(25_000, usd))
            assertEquals("$2.50", formatCompactReportCurrency(250, usd))
            assertEquals("$1K", formatCompactReportCurrency(100_000, usd))
            assertEquals("$2.5K", formatCompactReportCurrency(250_000, usd))
            assertEquals("$3.75K", formatCompactReportCurrency(375_000, usd))
            assertEquals("$1.2M", formatCompactReportCurrency(120_000_000, usd))
            assertEquals("$4B", formatCompactReportCurrency(400_000_000_000, usd))
            assertEquals("-$2.5K", formatCompactReportCurrency(-250_000, usd))
        }
    }

    @Test
    fun germanEurosKeepTheCommaAndTrailingSymbol() {
        val germany = Locale.GERMANY
        withPhoneLocale(germany) {
            val eur = settings("EUR")
            assertEquals(expected(germany, "EUR", 2.5, 1).replace("2,5", "2,5K"), formatCompactReportCurrency(250_000, eur))
            assertEquals(expected(germany, "EUR", 1.0, 0).replace("1", "1M"), formatCompactReportCurrency(100_000_000, eur))
            assertEquals(expected(germany, "EUR", 250.0, 0), formatCompactReportCurrency(25_000, eur))
        }
    }

    @Test
    fun indianRupeesUseTheRupeeSign() {
        val india = Locale.forLanguageTag("en-IN")
        withPhoneLocale(india) {
            val inr = settings("INR")
            assertEquals(expected(india, "INR", 2.5, 1).replace("2.5", "2.5K"), formatCompactReportCurrency(250_000, inr))
            assertEquals(expected(india, "INR", 12.0, 0).replace("12", "12M"), formatCompactReportCurrency(1_200_000_000, inr))
        }
    }

    private fun settings(currencyCode: String) = BudgetDisplaySettings(currencyCode, "", 2, null, false, null, false)

    private fun expected(
        locale: Locale,
        currencyCode: String,
        value: Double,
        digits: Int,
    ): String =
        NumberFormat
            .getCurrencyInstance(locale)
            .apply {
                currency = Currency.getInstance(currencyCode)
                minimumFractionDigits = digits
                maximumFractionDigits = digits
            }.format(value)

    private inline fun withPhoneLocale(
        locale: Locale,
        block: () -> Unit,
    ) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            block()
        } finally {
            Locale.setDefault(original)
        }
    }
}
