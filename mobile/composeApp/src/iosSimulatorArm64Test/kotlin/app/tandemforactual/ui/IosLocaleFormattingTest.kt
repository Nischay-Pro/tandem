package app.tandemforactual.ui

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.APP_LANGUAGE_LOCALE_KEY
import app.tandemforactual.ui.core.format.TransactionDateValidationStatus
import app.tandemforactual.ui.core.format.appFormattingLocale
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.keepTogether
import app.tandemforactual.ui.core.format.platformFormatCurrency
import app.tandemforactual.ui.core.format.platformFormatDate
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformFormatDecimal
import app.tandemforactual.ui.core.format.platformFormatDeviceCurrency
import app.tandemforactual.ui.core.format.platformFormatMonth
import app.tandemforactual.ui.core.format.platformFormatReportPercentage
import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformParseDecimalMinorUnits
import app.tandemforactual.ui.core.format.setAppFormattingLanguage
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionAmountNeedsFormatConfirmation
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.validateTransactionDate
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.formatTransactionListDate
import app.tandemforactual.ui.feature.accounts.accountListSubtitle
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.accounts_subtitle_off_budget
import app.tandemforactual.ui.generated.resources.bank_not_synced_yet
import app.tandemforactual.ui.generated.resources.sync_last_synced_at
import app.tandemforactual.ui.generated.resources.transactions_amount_use_comma
import app.tandemforactual.ui.generated.resources.transactions_amount_use_period
import app.tandemforactual.ui.generated.resources.transactions_amount_whole_only
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.CFTimeZoneCopyDefault
import platform.CoreFoundation.CFTimeZoneCreateWithName
import platform.CoreFoundation.CFTimeZoneSetDefault
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier

@OptIn(ExperimentalForeignApi::class)
class IosLocaleFormattingTest {
    @Test
    fun cachedIosFormattersPreserveBudgetCurrencyAndNumberRules() {
        val settings =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )

        repeat(20) {
            assertEquals("$1,234.56", platformFormatCurrency(123_456, settings))
            assertEquals("1,234.56", platformFormatDecimal(123_456, settings))
            assertEquals(123_456L, platformParseDecimalMinorUnits("1,234.56", settings))
        }
    }

    @Test
    fun amountParserRejectsSwappedMarksAndMalformedGroupingForEveryBudgetFormat() {
        val formats =
            listOf(
                "comma-dot" to ("12,50" to "12,34.56"),
                "dot-comma" to ("12.50" to "12.34,56"),
                "space-comma" to ("12.50" to "12\u202f34,56"),
                "apostrophe-dot" to ("12,50" to "12’34.56"),
                "comma-dot-in" to ("12,50" to "123,45,678.89"),
            )

        formats.forEach { (numberFormat, invalidInputs) ->
            val settings = settings(numberFormat)
            val formatted = platformFormatDecimal(123_456_789L, settings)
            assertEquals(123_456_789L, platformParseDecimalMinorUnits(formatted, settings), numberFormat)
            assertNull(platformParseDecimalMinorUnits(invalidInputs.first, settings), "$numberFormat decimal mark")
            assertNull(platformParseDecimalMinorUnits(invalidInputs.second, settings), "$numberFormat grouping")
            if (numberFormat == "comma-dot-in") {
                assertEquals(123_456_789L, platformParseDecimalMinorUnits("1,234,567.89", settings), "western grouping")
            }
        }
    }

    @Test
    fun transactionAmountsRejectKeyboardDecimalMarksThatConflictWithBudgetFormat() {
        val dotBudget = settings("comma-dot")
        val commaBudget = settings("dot-comma")

        assertEquals(1_250L, platformParseDecimalMinorUnits("12.50", dotBudget))
        assertNull(platformParseDecimalMinorUnits("12,50", dotBudget))
        assertNull(platformParseDecimalMinorUnits("1,5", dotBudget))
        assertEquals(
            uiText(Res.string.transactions_amount_use_period, "12.00"),
            transactionAmountInputError("1,5", dotBudget),
        )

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

    @Test
    fun amountParserUsesZeroTwoAndThreeDigitCurrenciesOnIos() {
        val yen = settings("comma-dot", fractionDigits = 0).copy(currencyCode = "JPY", currencySymbol = "¥")
        val usd = settings("comma-dot")
        val threeDigitUs = settings("comma-dot", fractionDigits = 3)
        val threeDigitGerman = settings("dot-comma", fractionDigits = 3)

        assertEquals(150_000L, platformParseDecimalMinorUnits("1,500", yen))
        assertEquals(150L, platformParseDecimalMinorUnits("1.50", yen))
        assertNull(platformParseDecimalMinorUnits("1.500", yen))
        assertEquals(1_250L, platformParseDecimalMinorUnits("12.50", usd))
        assertNull(platformParseDecimalMinorUnits("12,50", usd))
        assertEquals(1_234L, platformParseDecimalMinorUnits("12.34", threeDigitUs))
        assertNull(platformParseDecimalMinorUnits("12.345", threeDigitUs), "a third decimal can't be stored")
        assertEquals(1_234L, platformParseDecimalMinorUnits("12,34", threeDigitGerman))
        assertNull(platformParseDecimalMinorUnits("12,345", threeDigitGerman))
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
                val displaySettings = settings(numberFormat, fractionDigits)
                val groupedInteger = "1${groupingMark}234${groupingMark}567"
                val malformedGrouping = "1234${groupingMark}567"
                val expectedGroupedMinorUnits = 123_456_700L

                assertEquals(
                    expectedGroupedMinorUnits,
                    platformParseDecimalMinorUnits(groupedInteger, displaySettings),
                    "$numberFormat/$fractionDigits grouped integer",
                )
                assertNull(
                    platformParseDecimalMinorUnits(malformedGrouping, displaySettings),
                    "$numberFormat/$fractionDigits malformed grouping",
                )
                val wholeAmount = if (fractionDigits == 0) 123_456_700L else 123_456_789L
                assertEquals(
                    wholeAmount,
                    platformParseDecimalMinorUnits(platformFormatDecimal(wholeAmount, displaySettings), displaySettings),
                    "$numberFormat/$fractionDigits formatted round trip",
                )

                if (fractionDigits == 0) {
                    assertEquals(
                        1_234L,
                        platformParseDecimalMinorUnits("12${decimalMark}34", displaySettings),
                        "$numberFormat keeps a stored fraction in a whole currency",
                    )
                } else {
                    assertParsesTypedDecimals(numberFormat, decimalMark, groupingMark, displaySettings)
                }
            }
        }
    }

    @Test
    fun generatedAmountsRoundTripAcrossEveryBudgetNumberFormatAndScaleOnIos() {
        val random = Random(317_2026)
        val formats = listOf("comma-dot", "dot-comma", "space-comma", "apostrophe-dot", "comma-dot-in")

        formats.forEach { numberFormat ->
            listOf(0, 2, 3).forEach { fractionDigits ->
                val displaySettings = settings(numberFormat, fractionDigits)
                repeat(64) { sample ->
                    val amountMinor = random.nextLong(0L, 1_000_000_000_000L)
                    val formatted = platformFormatDecimal(amountMinor, displaySettings)

                    assertEquals(
                        amountMinor,
                        platformParseDecimalMinorUnits(formatted, displaySettings),
                        "seed=3172026 format=$numberFormat scale=$fractionDigits sample=$sample value=$formatted",
                    )
                }
            }
        }
    }

    @Test
    fun invalidAmountGuidanceAndConfirmationUseTheIosBudgetFormat() {
        val german = settings("dot-comma")
        val yen =
            german.copy(
                currencyCode = "JPY",
                currencySymbol = "¥",
                currencyFractionDigits = 0,
            )

        assertEquals(uiText(Res.string.transactions_amount_use_comma, "12,00"), transactionAmountInputError("12.50", german))
        assertEquals(uiText(Res.string.transactions_amount_whole_only), transactionAmountInputError("12.505", yen))
        assertTrue(transactionAmountNeedsFormatConfirmation("1234,56", 123_456, german))
        assertFalse(transactionAmountNeedsFormatConfirmation("1.234,56", 123_456, german))
        assertEquals("1.234,56", platformFormatDecimal(123_456, german))
    }

    @Test
    fun iosDateAndReportFormattersReturnStableNonemptyValues() {
        val month = platformFormatMonth(2026, 11, abbreviated = false)
        assertFalse(month.isBlank())
        assertEquals(month, platformFormatMonth(2026, 11, abbreviated = false))
        assertEquals(platformFormatDate(2026, 11, 7, includeYear = true), platformFormatDate(2026, 11, 7, includeYear = true))
        assertFalse(platformFormatDateAtEpochMilliseconds(1_794_087_360_000).isBlank())
        assertFalse(platformFormatReportPercentage(0.125).isBlank())
        assertFalse(platformFormatCurrency(123_456, null).isBlank())
    }

    @Test
    fun iosHiddenFractionsRoundHalfAwayFromZeroWithoutNegativeZero() {
        val hidden = settings("comma-dot").copy(hideFraction = true)
        assertEquals("$3", platformFormatCurrency(250, hidden))
        assertEquals("-$3", platformFormatCurrency(-250, hidden))
        assertEquals("$0", platformFormatCurrency(-40, hidden))
        assertEquals("1,500.50", platformFormatDecimal(150_050, settings("comma-dot", fractionDigits = 0)))
        assertFalse(platformFormatDeviceCurrency(-40, 0).contains("-"))
    }

    @Test
    fun iosMonthLabelsUseGregorianYears() {
        assertTrue(platformFormatMonth(2026, 11, abbreviated = false).contains("2026"))
        assertTrue(platformFormatMonth(2026, 11, abbreviated = true).contains("2026"))
    }

    @Test
    fun transactionDetailsAndListsShareTheAppDateFormatter() {
        val isoDate = "2026-11-07"
        val localizedDate = formatLiveDate(isoDate)

        assertEquals(localizedDate, displayTransactionDate(isoDate))
        assertEquals("Today", formatTransactionListDate(isoDate, isoDate))
        assertFalse(localizedDate.isBlank())
    }

    @Test
    fun selectedAppLanguageFormatsDatesInTheDeviceRegion() {
        val defaults = NSUserDefaults.standardUserDefaults
        val previousLanguage = defaults.objectForKey(APP_LANGUAGE_LOCALE_KEY)
        val deviceLocale = NSLocale.currentLocale
        val deviceRegion = deviceLocale.objectForKey(NSLocaleCountryCode)
        try {
            setAppFormattingLanguage("te")

            val locale = appFormattingLocale()
            assertTrue(locale.localeIdentifier.startsWith("te"), locale.localeIdentifier)
            assertEquals(deviceRegion, locale.objectForKey(NSLocaleCountryCode))
            assertFalse(platformFormatDate(2026, 11, 7, includeYear = true).isBlank())
            val month = platformFormatMonth(2026, 11, abbreviated = false)
            assertTrue(month.any { it in '\u0C00'..'\u0C7F' }, month)
        } finally {
            setAppFormattingLanguage(previousLanguage as? String)
        }
    }

    @Test
    fun cachedEpochDateFormatterTracksTheCurrentTimeZoneAcrossUtcMidnight() {
        val previousTimeZone = CFTimeZoneCopyDefault()
        val instant = 1_767_227_400_000L // 2026-01-01T00:30:00Z
        try {
            setDefaultTimeZone("America/Los_Angeles")
            val westCoastDate = platformFormatDateAtEpochMilliseconds(instant)

            setDefaultTimeZone("Pacific/Kiritimati")
            val eastDate = platformFormatDateAtEpochMilliseconds(instant)

            assertNotEquals(westCoastDate, eastDate)
        } finally {
            CFTimeZoneSetDefault(previousTimeZone)
            CFRelease(previousTimeZone)
        }
    }

    @Test
    fun cachedIsoDateFormatterTracksTheLocalDayAcrossUtcMidnight() {
        val previousTimeZone = CFTimeZoneCopyDefault()
        val instant = 1_767_227_400_000L // 2026-01-01T00:30:00Z
        try {
            setDefaultTimeZone("America/Los_Angeles")
            assertEquals("2025-12-31", platformIsoDateAtEpochMilliseconds(instant))

            setDefaultTimeZone("Pacific/Kiritimati")
            assertEquals("2026-01-01", platformIsoDateAtEpochMilliseconds(instant))
        } finally {
            CFTimeZoneSetDefault(previousTimeZone)
            CFRelease(previousTimeZone)
        }
    }

    @Test
    fun futureDateConfirmationBoundaryUsesTheLocalCalendarDay() {
        val previousTimeZone = CFTimeZoneCopyDefault()
        val instant = 1_767_227_400_000L // 2026-01-01T00:30:00Z
        try {
            setDefaultTimeZone("America/Los_Angeles")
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

            setDefaultTimeZone("Pacific/Kiritimati")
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
            CFTimeZoneSetDefault(previousTimeZone)
            CFRelease(previousTimeZone)
        }
    }

    private fun setDefaultTimeZone(identifier: String) {
        val name = CFStringCreateWithCString(null, identifier, kCFStringEncodingUTF8)!!
        val timeZone = CFTimeZoneCreateWithName(null, name, true)!!
        CFTimeZoneSetDefault(timeZone)
        CFRelease(timeZone)
        CFRelease(name)
    }

    @Test
    fun accountCardKeepsItsSyncSubtitleOnIos() {
        val checking = LiveAccountSummary("checking", "Checking", 12_300, AccountKind.BANK, offBudget = false)
        val closed = LiveAccountSummary("closed", "Closed", 0, AccountKind.SAVINGS, offBudget = false, closed = true)
        val offBudget = LiveAccountSummary("tracking", "Tracking", 4_500, AccountKind.INVESTMENT, offBudget = true)

        val synced = uiText(Res.string.sync_last_synced_at, keepTogether(formatDateAtEpochMilliseconds(1_794_087_360_000)))
        val link = LinkedAccount("checking", "Checking", "goCardless", "provider-1", "bank-1", "Bank", "2026-01-01", 1_794_087_360_000)
        assertEquals(synced, accountListSubtitle(checking, link))
        assertEquals(uiText(Res.string.bank_not_synced_yet), accountListSubtitle(checking, link.copy(lastSyncMillis = null)))
        assertEquals(uiText(Res.string.accounts_subtitle_off_budget, synced), accountListSubtitle(offBudget, link))
        assertEquals(uiText(Res.string.accounts_closed_label), accountListSubtitle(closed, link))
    }

    private fun assertParsesTypedDecimals(
        numberFormat: String,
        decimalMark: Char,
        groupingMark: Char,
        displaySettings: BudgetDisplaySettings,
    ) {
        val fractionDigits = displaySettings.currencyFractionDigits
        val fractionalDigits = "123".take(minOf(fractionDigits, 2))
        val validAmount = "12${decimalMark}$fractionalDigits"
        val expectedMinorUnits = "12${fractionalDigits.padEnd(2, '0')}".toLong()
        val groupingMarkAsDecimal = "12${groupingMark}${fractionalDigits.take(2)}"
        assertEquals(
            expectedMinorUnits,
            platformParseDecimalMinorUnits(validAmount, displaySettings),
            "$numberFormat/$fractionDigits typed decimal",
        )
        assertEquals(
            "1234567$fractionalDigits".toLong(),
            platformParseDecimalMinorUnits(
                "1${groupingMark}234${groupingMark}567${decimalMark}$fractionalDigits",
                displaySettings,
            ),
            "$numberFormat/$fractionDigits typed grouping and decimal",
        )
        assertNull(
            platformParseDecimalMinorUnits(groupingMarkAsDecimal, displaySettings),
            "$numberFormat/$fractionDigits grouping mark is not a decimal",
        )
        assertNull(
            platformParseDecimalMinorUnits("12${decimalMark}${fractionalDigits}0", displaySettings),
            "$numberFormat/$fractionDigits excess fractional digit",
        )
        assertNull(
            platformParseDecimalMinorUnits("1234${groupingMark}567${decimalMark}$fractionalDigits", displaySettings),
            "$numberFormat/$fractionDigits malformed grouped decimal",
        )
    }

    private fun settings(
        numberFormat: String,
        fractionDigits: Int = 2,
    ) = BudgetDisplaySettings(
        currencyCode = "USD",
        currencySymbol = "$",
        currencyFractionDigits = fractionDigits,
        numberFormat = numberFormat,
        hideFraction = false,
        currencySymbolPosition = "before",
        currencySpaceBetweenAmountAndSymbol = false,
    )
}
