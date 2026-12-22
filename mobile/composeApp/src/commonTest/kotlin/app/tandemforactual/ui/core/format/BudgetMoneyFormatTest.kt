package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetMoneyFormatTest {
    private fun settings(
        symbol: String = "",
        numberFormat: String? = "comma-dot",
        hideFraction: Boolean = false,
        position: String? = "before",
        space: Boolean = false,
        digits: Int = 2,
    ) = BudgetDisplaySettings(
        currencyCode = if (symbol.isEmpty()) "" else "XXX",
        currencySymbol = symbol,
        currencyFractionDigits = digits,
        numberFormat = numberFormat,
        hideFraction = hideFraction,
        currencySymbolPosition = position,
        currencySpaceBetweenAmountAndSymbol = space,
    )

    @Test
    fun everyNumberFormatGroupsAndMarksDecimalsAsActualDoes() {
        val shown =
            mapOf(
                "comma-dot" to listOf("1,234.56", "1,235"),
                "dot-comma" to listOf("1.234,56", "1.235"),
                "space-comma" to listOf("1\u202F234,56", "1\u202F235"),
                "apostrophe-dot" to listOf("1’234.56", "1’235"),
                "comma-dot-in" to listOf("1,234.56", "1,235"),
                null to listOf("1,234.56", "1,235"),
                "unknown" to listOf("1,234.56", "1,235"),
            )
        shown.forEach { (numberFormat, expected) ->
            assertEquals(expected[0], formatCurrency(123_456, settings(numberFormat = numberFormat)), numberFormat)
            assertEquals(expected[1], formatCurrency(123_456, settings(numberFormat = numberFormat, hideFraction = true)), numberFormat)
        }
        assertEquals("12,34,56,789.00", formatCurrency(12_345_678_900, settings(numberFormat = "comma-dot-in")))
        assertEquals("123", formatCurrency(12_300, settings(hideFraction = true)))
        assertEquals("0.05", formatCurrency(5, settings()))
    }

    @Test
    fun aBudgetWithNoCurrencyNeverShowsASymbolWhateverItsPlacement() {
        assertEquals("1,234.56", formatCurrency(123_456, settings(position = "after", space = true)))
        assertEquals("-1,234.56", formatCurrency(-123_456, settings(position = null)))
        assertEquals("1,234.56", formatBudgetCurrency(123_456, settings()))
    }

    @Test
    fun theSymbolGoesBeforeUnlessSetAfterWithTheNarrowSpaceWhenSet() {
        val euro = settings(symbol = "€", numberFormat = "dot-comma")
        assertEquals("€1.234,56", formatCurrency(123_456, euro))
        assertEquals("€1.234,56", formatCurrency(123_456, euro.copy(currencySymbolPosition = null)))
        assertEquals("-€1.234,56", formatCurrency(-123_456, euro))
        assertEquals("€\u202F1.234,56", formatCurrency(123_456, euro.copy(currencySpaceBetweenAmountAndSymbol = true)))
        assertEquals("1.234,56€", formatCurrency(123_456, euro.copy(currencySymbolPosition = "after")))
        val spacedAfter = euro.copy(currencySymbolPosition = "after", currencySpaceBetweenAmountAndSymbol = true)
        assertEquals("1.234,56\u202F€", formatCurrency(123_456, spacedAfter))
        assertEquals("-1.234,56\u202F€", formatCurrency(-123_456, spacedAfter))
        assertEquals("-1.235\u202F€", formatCurrency(-123_456, spacedAfter.copy(hideFraction = true)))
    }

    @Test
    fun decimalsFollowTheCurrencyAndRoundHalfAwayFromZero() {
        val yen = settings(symbol = "¥", digits = 0)
        assertEquals("¥1,500", formatCurrency(150_000, yen))
        assertEquals("¥1,501", formatCurrency(150_050, yen))
        assertEquals("¥0", formatCurrency(-49, yen))
        assertEquals("-¥1", formatCurrency(-50, yen))
        assertEquals("$12.340", formatCurrency(1_234, settings(symbol = "$", digits = 3)))
        assertEquals("12.4", formatBudgetMoney(1_235, settings(), decimals = 1))
        assertEquals("-92,233,720,368,547,758.08", formatGroupedNumber(Long.MIN_VALUE, 2, budgetSeparators(null)))
    }

    @Test
    fun signedAmountsFollowActualsFinancialWithSign() {
        assertEquals("+0.00", formatSignedCurrency(0, settings()))
        assertEquals("+$1.00", formatSignedCurrency(100, settings(symbol = "$")))
        assertEquals("-$1.00", formatSignedCurrency(-100, settings(symbol = "$")))
        assertEquals("0", formatSignedCurrency(-40, settings(hideFraction = true)))
    }

    @Test
    fun reportFiguresUseTheBudgetsFormat() {
        val euro = settings(symbol = "€", numberFormat = "dot-comma", position = "after", space = true)
        assertEquals("1.234,56\u202F€", formatReportCurrency(123_456, euro))
        assertEquals("1.235\u202F€", formatReportCurrency(123_456, euro.copy(hideFraction = true)))
    }

    @Test
    fun compactAmountsShortenInTheBudgetsFormat() {
        val usd = settings(symbol = "$")
        assertEquals("$0", formatCompactReportCurrency(0, usd))
        assertEquals("$250", formatCompactReportCurrency(25_000, usd))
        assertEquals("$2.50", formatCompactReportCurrency(250, usd))
        assertEquals("$3", formatCompactReportCurrency(250, usd.copy(hideFraction = true)))
        assertEquals("$1K", formatCompactReportCurrency(100_000, usd))
        assertEquals("$2.5K", formatCompactReportCurrency(250_000, usd))
        assertEquals("$3.75K", formatCompactReportCurrency(375_000, usd))
        assertEquals("$1.2M", formatCompactReportCurrency(120_000_000, usd))
        assertEquals("$4B", formatCompactReportCurrency(400_000_000_000, usd))
        assertEquals("-$2.5K", formatCompactReportCurrency(-250_000, usd))
        val euro = settings(symbol = "€", numberFormat = "dot-comma", position = "after", space = true)
        assertEquals("2,5K\u202F€", formatCompactReportCurrency(250_000, euro))
        assertEquals("12M", formatCompactReportCurrency(1_200_000_000, settings(numberFormat = "comma-dot-in")))
    }

    @Test
    fun editedAmountsKeepEveryDecimalAndReadBackInEveryFormat() {
        val examples =
            mapOf(
                "comma-dot" to "1,234,567.89",
                "dot-comma" to "1.234.567,89",
                "space-comma" to "1\u202F234\u202F567,89",
                "apostrophe-dot" to "1’234’567.89",
                "comma-dot-in" to "12,34,567.89",
                null to "1,234,567.89",
            )
        examples.forEach { (numberFormat, text) ->
            val budget = settings(numberFormat = numberFormat, hideFraction = true)
            assertEquals(text, formatAmount(123_456_789, budget), numberFormat)
            assertEquals(123_456_789L, parseAmountMinorUnits(text, budget), numberFormat)
        }
    }

    @Test
    fun aStoredFractionShowsWhileEditingACurrencyWithoutDecimals() {
        val yen = settings(symbol = "¥", digits = 0)
        assertEquals("1,500", formatAmount(150_000, yen))
        assertEquals("1,500.50", formatAmount(150_050, yen))
        assertEquals("1.500,05", formatAmount(150_005, yen.copy(numberFormat = "dot-comma")))
        listOf(150_000L, 150_050L, 150_005L, -150_050L, 50L, 0L).forEach { stored ->
            assertEquals(stored, parseAmountMinorUnits(formatAmount(stored, yen), yen))
        }
        assertEquals(150_050L, parseAmountMinorUnits("1500.5", yen))
        assertEquals(null, parseAmountMinorUnits("1.500", yen))
    }

    @Test
    fun keypadUnitsAreWholeInACurrencyWithoutDecimals() {
        assertEquals(1_500L, typedUnits(150_000, 0))
        assertEquals(1_501L, typedUnits(150_050, 0))
        assertEquals(150_050L, typedUnits(150_050, 2))
    }
}
