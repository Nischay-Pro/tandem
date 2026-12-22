package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.formatTransactionListDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_format_hint
import app.tandemforactual.ui.generated.resources.transactions_amount_too_many_decimals
import app.tandemforactual.ui.generated.resources.transactions_amount_use_comma
import app.tandemforactual.ui.generated.resources.transactions_amount_use_period
import app.tandemforactual.ui.generated.resources.transactions_amount_whole_only
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocaleFormattingTest {
    @Test
    fun wholePercentagesUseThePhoneLocalePercentFormat() {
        withPhoneLocale(Locale.FRANCE) {
            val expected =
                NumberFormat
                    .getPercentInstance(Locale.FRANCE)
                    .apply {
                        minimumFractionDigits = 0
                        maximumFractionDigits = 0
                    }.format(0.13)

            assertEquals(expected, wholePercent(1_250))
        }
    }

    @Test
    fun exactPercentagesKeepTwoDecimalsAsActualsDonutDoes() {
        withPhoneLocale(Locale.US) {
            assertEquals("12.50%", platformFormatExactPercentage(0.125))
            assertEquals("0.00%", platformFormatExactPercentage(-0.2))
        }
    }

    @Test
    fun transactionDatesUseThePhoneLocaleMediumDateFormat() {
        withPhoneLocale(Locale.US) {
            val expected = "May 14, 2026"
            assertEquals(expected, platformFormatDate(2026, 5, 14, includeYear = true))
            assertEquals(expected, formatLiveDate("2026-05-14"))
            assertEquals(expected, displayTransactionDate("2026-05-14"))
            assertEquals("Today", formatTransactionListDate("2026-05-14", "2026-05-14"))
            assertEquals("Yesterday", formatTransactionListDate("2026-05-13", "2026-05-14"))
            assertEquals("May 12, 2026", formatTransactionListDate("2026-05-12", "2026-05-14"))
        }
        withPhoneLocale(Locale.UK) {
            val expected = "14 May 2026"
            assertEquals(expected, platformFormatDate(2026, 5, 14, includeYear = true))
            assertEquals(expected, formatLiveDate("2026-05-14"))
            assertEquals(expected, displayTransactionDate("2026-05-14"))
            assertEquals("12 May 2026", formatTransactionListDate("2026-05-12", "2026-05-14"))
        }
    }

    @Test
    fun isoDatesStayGregorianBeforeFormattingWithALocalizedCalendar() {
        val thaiBuddhist = Locale.forLanguageTag("th-TH-u-ca-buddhist")
        withPhoneLocale(thaiBuddhist) {
            val expectedDate =
                GregorianCalendar(thaiBuddhist)
                    .apply {
                        clear()
                        set(2026, Calendar.NOVEMBER, 28, 12, 0, 0)
                    }.time
            val expectedLabel = DateFormat.getDateInstance(DateFormat.MEDIUM, thaiBuddhist).format(expectedDate)

            assertEquals(expectedLabel, formatLiveDate("2026-11-28"))
            assertEquals(Calendar.SATURDAY, platformWeekday(2026, 11, 28))
        }
    }

    @Test
    fun monthYearLabelsUseThePhoneLocalesOrderingAndMonthNames() {
        withPhoneLocale(Locale.US) {
            assertEquals("November 2026", platformFormatMonth(2026, 11, abbreviated = false))
            assertEquals("Nov 2026", platformFormatMonth(2026, 11, abbreviated = true))
            assertEquals("Nov", formatShortMonthName(11))
        }
        withPhoneLocale(Locale.JAPAN) {
            assertEquals("2026年11月", platformFormatMonth(2026, 11, abbreviated = false))
            assertEquals("11月", formatShortMonthName(11))
        }
        withPhoneLocale(Locale.forLanguageTag("es-ES")) {
            assertEquals("noviembre de 2026", platformFormatMonth(2026, 11, abbreviated = false))
        }
        withPhoneLocale(Locale.forLanguageTag("th-TH-u-ca-buddhist")) {
            assertTrue(platformFormatMonth(2026, 11, abbreviated = false).endsWith("2026"))
        }
    }

    @Test
    fun relativeTransactionDatesUseCalendarDaysAcrossMonthAndYearBoundaries() {
        assertEquals("Today", formatTransactionListDate("2026-01-01", "2026-01-01"))
        assertEquals("Yesterday", formatTransactionListDate("2025-12-31", "2026-01-01"))
        assertEquals("Yesterday", formatTransactionListDate("2024-03-01", "2024-03-02"))
        assertEquals("Undated", formatTransactionListDate(null, "2026-01-01"))
    }

    @Test
    fun relativeTransactionDateLabelsCanFollowTheSelectedAppLanguage() {
        val labels = TransactionDateLabels(today = "ఈ రోజు", yesterday = "నిన్న", undated = "తేదీ లేదు")

        assertEquals("ఈ రోజు", formatTransactionListDate("2026-01-01", "2026-01-01", labels))
        assertEquals("నిన్న", formatTransactionListDate("2025-12-31", "2026-01-01", labels))
        assertEquals("తేదీ లేదు", formatTransactionListDate(null, "2026-01-01", labels))
    }

    @Test
    fun epochDateFormattingUsesTheLocalDayAcrossUtcMidnight() {
        val previousLocale = Locale.getDefault()
        val previousTimeZone = TimeZone.getDefault()
        val instant = Instant.parse("2026-01-01T00:30:00Z").toEpochMilli()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals("Dec 31, 2025", platformFormatDateAtEpochMilliseconds(instant))

            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
            assertEquals("Jan 1, 2026", platformFormatDateAtEpochMilliseconds(instant))
        } finally {
            TimeZone.setDefault(previousTimeZone)
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun isoDateFormattingUsesTheLocalDayAcrossUtcMidnight() {
        val previousTimeZone = TimeZone.getDefault()
        val instant = Instant.parse("2026-01-01T00:30:00Z").toEpochMilli()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals("2025-12-31", platformIsoDateAtEpochMilliseconds(instant))

            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
            assertEquals("2026-01-01", platformIsoDateAtEpochMilliseconds(instant))
        } finally {
            TimeZone.setDefault(previousTimeZone)
        }
    }

    @Test
    fun futureDateConfirmationBoundaryUsesTheLocalCalendarDay() {
        val previousTimeZone = TimeZone.getDefault()
        val instant = Instant.parse("2026-01-01T00:30:00Z").toEpochMilli()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val westCoastToday = platformIsoDateAtEpochMilliseconds(instant)
            assertEquals("2025-12-31", westCoastToday)
            assertEquals(
                TransactionDateValidationStatus.VALID,
                validateTransactionDate("2035-12-31", westCoastToday).status,
            )
            assertEquals(
                TransactionDateValidationStatus.CONFIRMATION_REQUIRED,
                validateTransactionDate("2036-01-01", westCoastToday).status,
            )

            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
            val eastToday = platformIsoDateAtEpochMilliseconds(instant)
            assertEquals("2026-01-01", eastToday)
            assertEquals(
                TransactionDateValidationStatus.VALID,
                validateTransactionDate("2036-01-01", eastToday).status,
            )
            assertEquals(
                TransactionDateValidationStatus.CONFIRMATION_REQUIRED,
                validateTransactionDate("2036-01-02", eastToday).status,
            )
        } finally {
            TimeZone.setDefault(previousTimeZone)
        }
    }

    @Test
    fun selectedBudgetCurrencyAndPrecisionOverrideThePhoneLocale() {
        withPhoneLocale(Locale.JAPAN) {
            val cad = displaySettings(currencyCode = "CAD", numberFormat = "comma-dot")
            assertEquals("CA$1,234.56", platformFormatCurrency(123_456, cad))
            assertEquals("-CA$1,234.56", platformFormatCurrency(-123_456, cad))

            val spacedSuffixCad = cad.copy(currencySymbolPosition = "after", currencySpaceBetweenAmountAndSymbol = true)
            assertEquals("-1,234.56\u202FCA$", platformFormatCurrency(-123_456, spacedSuffixCad))

            val usd = displaySettings(currencyCode = "USD", numberFormat = "comma-dot")

            assertEquals("$1,234.56", platformFormatCurrency(123_456, usd))
            assertEquals("1,234.56", platformFormatDecimal(123_456, usd))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1,234.56", usd))

            // Actual stores yen in hundredths too, so ¥1,500 is 150,000 whatever the currency's own decimals.
            val jpy = displaySettings(currencyCode = "JPY", numberFormat = "comma-dot")
            assertEquals("¥1,500", platformFormatCurrency(150_000, jpy))
            assertEquals("1,500", platformFormatDecimal(150_000, jpy))
            assertEquals(150_000L, platformParseDecimalMinorUnits("1,500", jpy))
            assertEquals(150_050L, platformParseDecimalMinorUnits("1,500.5", jpy))
            assertEquals("1,500.50", platformFormatDecimal(150_050, jpy))

            val clp =
                displaySettings(
                    currencyCode = "CLP",
                    currencySymbol = "CLP$",
                    currencyFractionDigits = 2,
                    numberFormat = "dot-comma",
                )
            assertEquals("CLP$1.234,56", platformFormatCurrency(123_456, clp))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1.234,56", clp))

            val irr =
                displaySettings(
                    currencyCode = "IRR",
                    currencySymbol = "﷼",
                    currencyFractionDigits = 0,
                    numberFormat = "comma-dot",
                    currencySymbolPosition = "after",
                )
            assertEquals("123,456﷼", platformFormatCurrency(12_345_600, irr))
            assertEquals("123,456", platformFormatDecimal(12_345_600, irr))
            assertEquals(12_345_600L, platformParseDecimalMinorUnits("123,456", irr))
        }
    }

    @Test
    fun actualNumberFormatIsUsedAndHiddenFractionsDoNotChangeEditValues() {
        withPhoneLocale(Locale.JAPAN) {
            val german = displaySettings(currencyCode = "USD", numberFormat = "dot-comma")
            assertEquals("$1.234,56", platformFormatCurrency(123_456, german))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1.234,56", german))

            val hideFraction = german.copy(hideFraction = true)
            assertEquals("$1.235", platformFormatCurrency(123_456, hideFraction))
            assertEquals("1.234,56", platformFormatDecimal(123_456, hideFraction))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1.234,56", hideFraction))
        }
    }

    @Test
    fun amountParsingRejectsSwappedDecimalMarksAndMalformedGrouping() {
        val us = displaySettings(currencyCode = "USD", numberFormat = "comma-dot")
        val germany = displaySettings(currencyCode = "EUR", numberFormat = "dot-comma", currencySymbol = "€")

        assertEquals(1_250L, platformParseDecimalMinorUnits("12.50", us))
        assertEquals(1_250L, platformParseDecimalMinorUnits("12.5", us))
        assertNull(platformParseDecimalMinorUnits("12,50", us))
        assertNull(platformParseDecimalMinorUnits("1,5", us))
        assertEquals(123_456L, platformParseDecimalMinorUnits("1,234.56", us))
        assertNull(platformParseDecimalMinorUnits("12,34.56", us))

        assertEquals(1_250L, platformParseDecimalMinorUnits("12,50", germany))
        assertEquals(1_250L, platformParseDecimalMinorUnits("12,5", germany))
        assertNull(platformParseDecimalMinorUnits("12.50", germany))
        assertNull(platformParseDecimalMinorUnits("12.5", germany))
        assertEquals(123_456L, platformParseDecimalMinorUnits("1.234,56", germany))
        assertEquals(123_456L, platformParseDecimalMinorUnits("1234,56", germany))
        assertNull(platformParseDecimalMinorUnits("1.23.4,56", germany))
    }

    @Test
    fun amountParsingRejectsTheOtherDecimalMarkForEveryBudgetFormat() {
        val cases =
            listOf(
                displaySettings("USD", "comma-dot") to "12,50",
                displaySettings("EUR", "dot-comma", "€") to "12.50",
                displaySettings("EUR", "space-comma", "€") to "12.50",
                displaySettings("CHF", "apostrophe-dot", "CHF") to "12,50",
                displaySettings("INR", "comma-dot-in", "₹") to "12,50",
            )

        cases.forEach { (settings, swappedDecimal) ->
            assertNull(platformParseDecimalMinorUnits(swappedDecimal, settings), settings.numberFormat)
        }
    }

    @Test
    fun transactionAmountsRejectKeyboardDecimalMarksThatConflictWithBudgetFormat() {
        val dotBudget = displaySettings("USD", "comma-dot")
        val commaBudget = displaySettings("EUR", "dot-comma", "€")

        withPhoneLocale(Locale.GERMANY) {
            assertEquals(1_250L, platformParseDecimalMinorUnits("12.50", dotBudget))
            assertNull(platformParseDecimalMinorUnits("12,50", dotBudget))
            assertNull(platformParseDecimalMinorUnits("1,5", dotBudget))
            assertEquals(
                uiText(Res.string.transactions_amount_use_period, "12.00"),
                transactionAmountInputError("1,5", dotBudget),
            )
        }

        withPhoneLocale(Locale.US) {
            assertEquals(1_250L, platformParseDecimalMinorUnits("12,50", commaBudget))
            assertNull(platformParseDecimalMinorUnits("12.50", commaBudget))
            assertNull(platformParseDecimalMinorUnits("12.5", commaBudget))
            assertEquals(
                uiText(Res.string.transactions_amount_use_comma, "12,00"),
                transactionAmountInputError("12.50", commaBudget),
            )
            assertEquals(
                uiText(Res.string.transactions_amount_use_comma, "12,00"),
                transactionAmountInputError("12.5", commaBudget),
            )
        }
    }

    @Test
    fun threeDecimalCurrenciesTakeTheHundredthsActualStores() {
        val us = displaySettings("USD", "comma-dot", currencyFractionDigits = 3)
        val germany = displaySettings("EUR", "dot-comma", "€", currencyFractionDigits = 3)

        assertEquals(1_234L, platformParseDecimalMinorUnits("12.34", us))
        assertNull(platformParseDecimalMinorUnits("12.345", us), "a third decimal can't be stored")
        assertEquals("12.34", platformFormatDecimal(1_234L, us))
        assertEquals("$12.340", platformFormatCurrency(1_234L, us))

        assertEquals(1_234L, platformParseDecimalMinorUnits("12,34", germany))
        assertNull(platformParseDecimalMinorUnits("12,345", germany))
        assertEquals("12,34", platformFormatDecimal(1_234L, germany))
    }

    @Test
    fun invalidAmountMessageNamesTheBudgetDecimalMark() {
        val us = displaySettings(currencyCode = "USD", numberFormat = "comma-dot")
        val germany = displaySettings(currencyCode = "EUR", numberFormat = "dot-comma", currencySymbol = "€")
        val yen = displaySettings(currencyCode = "JPY", numberFormat = "comma-dot", currencySymbol = "¥", currencyFractionDigits = 0)

        assertEquals(uiText(Res.string.transactions_amount_use_period, "12.00"), transactionAmountInputError("12,50", us))
        assertEquals(uiText(Res.string.transactions_amount_use_comma, "12,00"), transactionAmountInputError("12.50", germany))
        assertEquals(uiText(Res.string.transactions_amount_whole_only), transactionAmountInputError("12.505", yen))
        assertEquals(uiText(Res.string.transactions_amount_too_many_decimals, "12.00"), transactionAmountInputError("45.006", us))
        assertEquals(uiText(Res.string.transactions_amount_too_many_decimals, "12,00"), transactionAmountInputError("45,006", germany))
        assertEquals(uiText(Res.string.transactions_amount_format_hint), transactionAmountInputError("45.0a", us))
        assertEquals(uiText(Res.string.transactions_amount_format_hint), transactionAmountInputError("12,50", null))
        val unset = us.copy(numberFormat = null)
        assertEquals(uiText(Res.string.transactions_amount_use_period, "12.00"), transactionAmountInputError("12,50", unset))
    }

    @Test
    fun nonCanonicalParsedAmountsRequireAFormattedPreviewConfirmation() {
        val us = displaySettings(currencyCode = "USD", numberFormat = "comma-dot")
        val germany = displaySettings(currencyCode = "EUR", numberFormat = "dot-comma", currencySymbol = "€")

        assertFalse(transactionAmountNeedsFormatConfirmation("1,234.56", 123_456, us))
        assertTrue(transactionAmountNeedsFormatConfirmation("1234,56", 123_456, germany))
        assertEquals("1.234,56", formatAmount(123_456, germany))
    }

    @Test
    fun amountParsingUsesValidGroupingForEveryBudgetNumberFormat() {
        val examples =
            listOf(
                displaySettings("USD", "comma-dot") to "1,234,567.89",
                displaySettings("EUR", "dot-comma", "€") to "1.234.567,89",
                displaySettings("EUR", "space-comma", "€") to "1\u202f234\u202f567,89",
                displaySettings("CHF", "apostrophe-dot", "CHF") to "1’234’567.89",
                displaySettings("INR", "comma-dot-in", "₹") to "12,34,567.89",
            )

        examples.forEach { (settings, formatted) ->
            assertEquals(123_456_789L, platformParseDecimalMinorUnits(formatted, settings), formatted)
            val platformFormatted = platformFormatDecimal(123_456_789L, settings)
            assertEquals(
                123_456_789L,
                platformParseDecimalMinorUnits(platformFormatted, settings),
                "${settings.numberFormat}: $platformFormatted",
            )
        }

        val indian = displaySettings("INR", "comma-dot-in", "₹")
        assertEquals(123_456_789L, platformParseDecimalMinorUnits("1,234,567.89", indian))
        assertNull(platformParseDecimalMinorUnits("12,34.56", indian))
        assertEquals(12_345_600L, platformParseDecimalMinorUnits("123,456", displaySettings("JPY", "comma-dot", "¥", 0)))
        assertNull(platformParseDecimalMinorUnits("123.456", displaySettings("JPY", "comma-dot", "¥", 0)))
    }

    @Test
    fun amountParserHandlesAllNumberFormatsAtZeroTwoAndThreeFractionDigits() {
        val formats =
            listOf(
                Triple("comma-dot", '.', ','),
                Triple("dot-comma", ',', '.'),
                Triple("space-comma", ',', '\u202f'),
                Triple("apostrophe-dot", '.', '\u2019'),
                Triple("comma-dot-in", '.', ','),
            )

        formats.forEach { (numberFormat, decimalMark, groupingMark) ->
            listOf(0, 2, 3).forEach { fractionDigits ->
                val settings = displaySettings("USD", numberFormat, currencyFractionDigits = fractionDigits)
                val groupedInteger = "1${groupingMark}234${groupingMark}567"
                val malformedGrouping = "1234${groupingMark}567"
                val expectedGroupedMinorUnits = 123_456_700L

                assertEquals(
                    expectedGroupedMinorUnits,
                    platformParseDecimalMinorUnits(groupedInteger, settings),
                    "$numberFormat/$fractionDigits grouped integer",
                )
                assertNull(
                    platformParseDecimalMinorUnits(malformedGrouping, settings),
                    "$numberFormat/$fractionDigits malformed grouping",
                )
                val wholeAmount = if (fractionDigits == 0) 123_456_700L else 123_456_789L
                assertEquals(
                    wholeAmount,
                    platformParseDecimalMinorUnits(platformFormatDecimal(wholeAmount, settings), settings),
                    "$numberFormat/$fractionDigits formatted round trip",
                )

                if (fractionDigits == 0) {
                    assertEquals(
                        1_234L,
                        platformParseDecimalMinorUnits("12${decimalMark}34", settings),
                        "$numberFormat keeps a stored fraction in a whole currency",
                    )
                } else {
                    assertTypedDecimals(numberFormat, fractionDigits, decimalMark, groupingMark, settings)
                }
            }
        }
    }

    private fun assertTypedDecimals(
        numberFormat: String,
        fractionDigits: Int,
        decimalMark: Char,
        groupingMark: Char,
        settings: BudgetDisplaySettings,
    ) {
        val fractionalDigits = "123".take(minOf(fractionDigits, 2))
        val validAmount = "12${decimalMark}$fractionalDigits"
        val expectedMinorUnits = "12${fractionalDigits.padEnd(2, '0')}".toLong()
        val groupingMarkAsDecimal = "12${groupingMark}${fractionalDigits.take(2)}"
        assertEquals(
            expectedMinorUnits,
            platformParseDecimalMinorUnits(validAmount, settings),
            "$numberFormat/$fractionDigits typed decimal",
        )
        assertEquals(
            "1234567$fractionalDigits".toLong(),
            platformParseDecimalMinorUnits("1${groupingMark}234${groupingMark}567${decimalMark}$fractionalDigits", settings),
            "$numberFormat/$fractionDigits typed grouping and decimal",
        )
        assertNull(
            platformParseDecimalMinorUnits(groupingMarkAsDecimal, settings),
            "$numberFormat/$fractionDigits grouping mark is not a decimal",
        )
        assertNull(
            platformParseDecimalMinorUnits("12${decimalMark}${fractionalDigits}0", settings),
            "$numberFormat/$fractionDigits excess fractional digit",
        )
        assertNull(
            platformParseDecimalMinorUnits("1234${groupingMark}567${decimalMark}$fractionalDigits", settings),
            "$numberFormat/$fractionDigits malformed grouped decimal",
        )
    }

    @Test
    fun generatedAmountsRoundTripAcrossEveryBudgetNumberFormatAndScale() {
        val random = Random(317_2026)
        val formats = listOf("comma-dot", "dot-comma", "space-comma", "apostrophe-dot", "comma-dot-in")

        formats.forEach { numberFormat ->
            listOf(0, 2, 3).forEach { fractionDigits ->
                val settings = displaySettings("USD", numberFormat, currencyFractionDigits = fractionDigits)
                repeat(64) { sample ->
                    val amountMinor = random.nextLong(0L, 1_000_000_000_000L)
                    val formatted = platformFormatDecimal(amountMinor, settings)

                    assertEquals(
                        amountMinor,
                        platformParseDecimalMinorUnits(formatted, settings),
                        "seed=3172026 format=$numberFormat scale=$fractionDigits sample=$sample value=$formatted",
                    )
                }
            }
        }
    }

    @Test
    fun reusedFormatsFollowLocaleChanges() {
        fun samples() =
            listOf(
                platformFormatInteger(1_234_567),
                platformFormatReportPercentage(0.125),
                platformFormatMonth(2026, 5, abbreviated = false),
                platformFormatMonthName(5, abbreviated = true),
                platformFormatCurrency(123_456, null),
            )

        var us = emptyList<String>()
        var france = emptyList<String>()
        var usAgain = emptyList<String>()
        withPhoneLocale(Locale.US) { us = samples() }
        withPhoneLocale(Locale.FRANCE) { france = samples() }
        withPhoneLocale(Locale.US) { usAgain = samples() }

        assertEquals(us, usAgain)
        us.zip(france).forEach { (english, french) -> assertTrue(english != french, "$english / $french") }
        assertEquals("1,234,567", us[0])
    }

    @Test
    fun budgetAmountsIgnoreThePhoneLocaleOnceTheBudgetIsKnown() {
        withPhoneLocale(Locale.GERMANY) {
            val none = displaySettings(currencyCode = "", numberFormat = "comma-dot", currencySymbol = "")
            assertEquals("1,234.56", platformFormatCurrency(123_456, none))
            assertEquals("1,234.56", formatReportCurrency(123_456, none))
            assertEquals("1,234.56", platformFormatDecimal(123_456, none.copy(numberFormat = null)))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1,234.56", none.copy(numberFormat = null)))
        }
    }

    @Test
    fun beforeABudgetIsOpenAmountsFollowThePhone() {
        withPhoneLocale(Locale.GERMANY) {
            assertEquals("1.234,56", platformFormatDecimal(123_456, null))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1.234,56", null))
            assertTrue(platformFormatCurrency(123_456, null).contains("1.234,56"))
        }
        withPhoneLocale(Locale.forLanguageTag("en")) {
            assertEquals("1,234.56", platformFormatDecimal(123_456, null))
        }
    }

    private fun displaySettings(
        currencyCode: String,
        numberFormat: String,
        currencySymbol: String =
            when (currencyCode) {
                "CAD" -> "CA$"
                "JPY" -> "¥"
                else -> "$"
            },
        currencyFractionDigits: Int = if (currencyCode == "JPY") 0 else 2,
        currencySymbolPosition: String = "before",
    ): BudgetDisplaySettings =
        BudgetDisplaySettings(
            currencyCode = currencyCode,
            currencySymbol = currencySymbol,
            currencyFractionDigits = currencyFractionDigits,
            numberFormat = numberFormat,
            hideFraction = false,
            currencySymbolPosition = currencySymbolPosition,
            currencySpaceBetweenAmountAndSymbol = false,
        )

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

    @Test
    fun syncMomentsSayTodayOrYesterdayBeforeFallingBackToTheDate() {
        val now = 1_795_100_000_000L
        assertTrue(formatMomentAtEpochMilliseconds(now - 60_000L, now).startsWith("today at "))
        assertTrue(formatMomentAtEpochMilliseconds(now - 86_400_000L, now).startsWith("yesterday at "))
        val older = formatMomentAtEpochMilliseconds(now - 5 * 86_400_000L, now)
        assertTrue(older.startsWith(platformFormatDateAtEpochMilliseconds(now - 5 * 86_400_000L)))
        assertTrue(older.contains(" at "))
    }

    @Test
    fun convertsTypedAmountsToTheHundredthsActualStores() {
        assertEquals(0, typedAmountDigits(0))
        assertEquals(2, typedAmountDigits(3))
        assertEquals(150_000L, storedHundredths(1_500, 0))
        assertEquals(1_234L, storedHundredths(1_234, 2))
        assertEquals(-12_340L, storedHundredths(-1_234, 1))
        assertNull(storedHundredths(Long.MAX_VALUE / 10 + 1, 1))
        assertNull(storedHundredths(Long.MIN_VALUE / 10 - 1, 1))
    }
}
