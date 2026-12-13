package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.decodeStatementBytes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_mixed_dates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StatementLocaleParsingTest {
    @Test
    fun readsQuickenApostropheYears() {
        val parsed =
            parseStatementImport(
                "quicken.qif",
                """
                !Type:Bank
                D1/ 5'26
                T-4.00
                PCafe
                ^
                D12/31'25
                T-5.00
                PMarket
                ^
                D 2/ 3'2026
                T-6.00
                PBakery
                ^
                """.trimIndent() + "\n",
            )

        assertEquals(listOf("2026-01-05", "2025-12-31", "2026-02-03"), parsed.transactions.map { it.date })
    }

    @Test
    fun oneDayFirstDateDecidesTheOrderForTheWholeFile() {
        val parsed =
            parseStatementImport(
                "day-first.csv",
                """
                Date,Payee,Amount
                05/04/2026,Cafe,1.00
                13/04/2026,Market,2.00
                """.trimIndent() + "\n",
                dateOrder = StatementDateOrder.MONTH_DAY_YEAR,
            )

        assertEquals(listOf("2026-04-05", "2026-04-13"), parsed.transactions.map { it.date })
    }

    @Test
    fun oneMonthFirstDateDecidesTheOrderForTheWholeFile() {
        val parsed =
            parseStatementImport(
                "month-first.qif",
                """
                !Type:Bank
                D04/05/2026
                T-1.00
                PCafe
                ^
                D04/13/2026
                T-2.00
                PMarket
                ^
                """.trimIndent() + "\n",
                dateOrder = StatementDateOrder.DAY_MONTH_YEAR,
            )

        assertEquals(listOf("2026-04-05", "2026-04-13"), parsed.transactions.map { it.date })
    }

    @Test
    fun ambiguousFilesUseTheChosenOrder() {
        val dayFirst =
            parseStatementImport("a.csv", "Date,Payee,Amount\n04/05/2026,Cafe,1.00\n", dateOrder = StatementDateOrder.DAY_MONTH_YEAR)
        val monthFirst =
            parseStatementImport("a.csv", "Date,Payee,Amount\n04/05/2026,Cafe,1.00\n", dateOrder = StatementDateOrder.MONTH_DAY_YEAR)

        assertEquals("2026-05-04", dayFirst.transactions.single().date)
        assertEquals("2026-04-05", monthFirst.transactions.single().date)
    }

    @Test
    fun filesThatMixDayFirstAndMonthFirstDatesAreRejected() {
        val error =
            assertFailsWith<StatementImportParseException> {
                parseStatementImport(
                    "mixed.csv",
                    """
                    Date,Payee,Amount
                    13/04/2026,Cafe,1.00
                    04/14/2026,Market,2.00
                    """.trimIndent() + "\n",
                )
            }

        assertEquals(uiText(Res.string.accounts_import_mixed_dates), error.text)
        assertEquals(
            StatementDateOrder.DAY_MONTH_YEAR,
            statementDateOrderFor(listOf("2026-04-13", "Apr 13, 2026"), StatementDateOrder.DAY_MONTH_YEAR),
        )
    }

    @Test
    fun readsSwissApostropheGroupingAndMoreCurrencyMarks() {
        assertEquals(123_450L, parseMoney("1'234.50", 2, "apostrophe-dot"))
        assertEquals(123_450L, parseMoney("CHF 1’234.50", 2, "apostrophe-dot"))
        assertEquals(-123_456_789L, parseMoney("-1'234'567.89", 2, "apostrophe-dot"))
        assertEquals(123_456L, parseMoney("R$ 1.234,56", 2, "dot-comma"))
        assertEquals(123_450L, parseMoney("1 234,50 kr", 2, "space-comma"))
        assertEquals(-4_200L, parseMoney("-42,00 zł", 2, "space-comma"))
        assertEquals(1_000L, parseMoney("Fr. 10.00", 2, "apostrophe-dot"))
        assertFailsWith<StatementImportParseException> { parseMoney("1'23.50", 2, "apostrophe-dot") }
        assertFailsWith<StatementImportParseException> { parseMoney("12'34", 2, "apostrophe-dot") }
    }

    @Test
    fun aThreeDigitGroupIsThousandsOnTwoDecimalBudgetsUnlessItUsesTheBudgetDecimalMark() {
        assertEquals(123_400L, parseMoney("1,234", 2, "comma-dot"))
        assertEquals(123_400L, parseMoney("1.234", 2, "dot-comma"))
        assertEquals(123_400L, parseMoney("1,234", 2, "apostrophe-dot"))
        assertEquals(-123_400L, parseMoney("(1,234)", 2, "comma-dot"))
        assertFailsWith<StatementImportParseException> { parseMoney("1.234", 2, "comma-dot") }
        assertFailsWith<StatementImportParseException> { parseMoney("1,234", 2, "dot-comma") }
    }

    @Test
    fun aBudgetWithoutANumberFormatReadsAmountsAsCommaDot() {
        assertEquals(123_400L, parseMoney("1,234", 2, null))
        assertEquals(-150_000L, parseMoney("-1,500", 2, null))
        assertEquals(123_456L, parseMoney("1,234.56", 2, null))
        assertFailsWith<StatementImportParseException> { parseMoney("1.234", 2, null) }
        val parsed =
            parseStatementImport(
                "default-format.csv",
                """
                Date,Payee,Amount
                11/01/2026,Rent,"-1,500"
                """.trimIndent() + "\n",
            )
        assertEquals(-150_000L, parsed.transactions.single().amountMinor)
    }

    @Test
    fun readsUppercaseMonthNamesAndStillDropsIsoTimes() {
        val order = StatementDateOrder.DAY_MONTH_YEAR
        assertEquals("2026-10-31", parseStatementDate("31 OCT 2026", order))
        assertEquals("2026-09-01", parseStatementDate("01 SEPT 2026", order))
        assertEquals("2026-08-05", parseStatementDate("5 AUGUST 2026", order))
        assertEquals("2026-10-27", parseStatementDate("TUE 27 OCT 2026", order))
        assertEquals("2026-10-29", parseStatementDate("Thursday, October 29, 2026", order))
        assertEquals("2026-10-31", parseStatementDate("2026-10-31T12:30:00Z", order))
        assertEquals("2026-10-31", parseStatementDate("20261031T123000", order))
        assertEquals(StatementDateOrder.DAY_MONTH_YEAR, statementDateOrderFor(listOf("31/10/2026T09:00"), order))
    }

    @Test
    fun readsMonthNamedDatesSeparatedByDashesSlashesOrDots() {
        val order = StatementDateOrder.MONTH_DAY_YEAR
        assertEquals("2026-10-31", parseStatementDate("31-Oct-2026", order))
        assertEquals("2026-10-31", parseStatementDate("31-OCT-26", order))
        assertEquals("2026-10-31", parseStatementDate("31/Oct/2026", order))
        assertEquals("2026-10-31", parseStatementDate("31.Oct.2026", order))
        assertEquals("2026-10-31", parseStatementDate("Oct-31-2026", order))
        assertEquals("2026-10-31", parseStatementDate("31 Oct. 2026", order))
        val parsed =
            parseStatementImport(
                "dashed.csv",
                """
                Date,Payee,Amount
                31-Oct-2026,Market,-4.00
                01-NOV-2026,Cafe,-2.00
                """.trimIndent() + "\n",
            )
        assertEquals(listOf("2026-10-31", "2026-11-01"), parsed.transactions.map { it.date })
    }

    @Test
    fun typeColumnOnlyFlipsAmountsOnExactDebitMarkers() {
        val parsed =
            parseStatementImport(
                "typed.csv",
                """
                Date,Payee,Type,Amount
                11/01/2026,Refund,Direct debit refund,25.00
                11/02/2026,Cashback,DEBIT_CARD,12.00
                11/03/2026,Gym,Debit,30.00
                11/04/2026,Bank,DR,5.00
                11/05/2026,Salary,CR,-100.00
                """.trimIndent() + "\n",
            )

        assertEquals(listOf(2_500L, 1_200L, -3_000L, -500L, 10_000L), parsed.transactions.map { it.amountMinor })
    }

    @Test
    fun qifAccountHeadersAreNotCountedAsSkippedRows() {
        val parsed =
            parseStatementImport(
                "with-account.qif",
                """
                !Option:AutoSwitch
                !Account
                NChecking
                TBank
                ^
                NSavings
                TBank
                ^
                !Clear:AutoSwitch
                !Account
                NChecking
                TBank
                !Type:Bank
                D11/01/2026
                T-4.00
                PCafe
                ^
                """.trimIndent() + "\n",
            )

        assertEquals(0, parsed.skippedRows)
        assertEquals(listOf(-400L), parsed.transactions.map { it.amountMinor })
        assertEquals("Cafe", parsed.transactions.single().payeeName)
        assertEquals(null, parsed.transactions.single().bankId)
    }

    @Test
    fun zeroDecimalCurrenciesAcceptStatementsThatPrintZeroCents() {
        assertEquals(150_000L, parseMoney("1500.00", 0, "comma-dot"))
        assertEquals(150_000L, parseMoney("1,500.00", 0, "comma-dot"))
        assertEquals(150_000L, parseMoney("1.500,0", 0, "dot-comma"))
        assertEquals(150_000L, parseMoney("¥1,500", 0, "comma-dot"))
        assertFailsWith<StatementImportParseException> { parseMoney("1500.50", 0, "comma-dot") }
        assertFailsWith<StatementImportParseException> { parseMoney("1500.000", 0, "comma-dot") }
    }

    @Test
    fun decodesOfxEntitiesInPayeesAndMemos() {
        val parsed =
            parseStatementImport(
                "entities.ofx",
                "<OFX><BANKTRANLIST><STMTTRN><DTPOSTED>20261104<TRNAMT>-18.50<FITID>e-1<NAME>AT&amp;T" +
                    "<MEMO>Caf&#233; &lt;3 &#x1F600; &bogus;</STMTTRN></BANKTRANLIST></OFX>",
            )

        assertEquals("AT&T", parsed.transactions.single().payeeName)
        assertEquals("Café <3 😀 &bogus;", parsed.transactions.single().notes)
        assertEquals("&#0; &#xD800;", decodeOfxEntities("&#0; &#xD800;"))
    }

    @Test
    fun decodesUtf16Statements() {
        val text = "Date,Payee,Amount\n11/01/2026,Café,-4.50\n"
        val littleEndianWithMark = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val bigEndianWithMark = text.toByteArray(Charsets.UTF_16)
        val littleEndianWithoutMark = text.toByteArray(Charsets.UTF_16LE)

        assertEquals(text, decodeStatementBytes(littleEndianWithMark))
        assertEquals(text, decodeStatementBytes(bigEndianWithMark))
        assertEquals(text, decodeStatementBytes(littleEndianWithoutMark))
        assertEquals(text, decodeStatementBytes(text.toByteArray(Charsets.UTF_16BE)))
        val parsed = parseStatementImport("utf16.csv", decodeStatementBytes(littleEndianWithMark))
        assertEquals("Café", parsed.transactions.single().payeeName)
        assertEquals(-450L, parsed.transactions.single().amountMinor)
    }

    @Test
    fun quotesInsideAnUnquotedFieldAreKeptAsText() {
        val parsed =
            parseStatementImport(
                "inch-marks.csv",
                """
                Date,Payee,Amount
                2026-10-01,Amazon 27" Monitor,-199.99
                2026-10-02,"Shelf, 12"" deep",-20.00
                2026-10-03,Board 4" wide,-5.00
                """.trimIndent() + "\n",
            )

        assertEquals(0, parsed.skippedRows)
        assertEquals(listOf("Amazon 27\" Monitor", "Shelf, 12\" deep", "Board 4\" wide"), parsed.transactions.map { it.payeeName })
        assertEquals(listOf(-19_999L, -2_000L, -500L), parsed.transactions.map { it.amountMinor })
        assertEquals(listOf(listOf("a", "b\"c", "d")), parseCsvRows(""" "a",b"c,d""", ','))
    }

    @Test
    fun amountsWithoutALeadingZeroAreRead() {
        assertEquals(50L, parseMoney(".50", 2, "comma-dot"))
        assertEquals(-99L, parseMoney("-.99", 2, "comma-dot"))
        assertEquals(50L, parseMoney(",50", 2, "dot-comma"))
        val parsed =
            parseStatementImport(
                "cents.qif",
                """
                !Type:Bank
                D11/01/2026
                T-.50
                PParking
                ^
                """.trimIndent() + "\n",
            )

        assertEquals(-50L, parsed.transactions.single().amountMinor)
    }

    @Test
    fun ofxAmountsIgnoreTheBudgetNumberFormat() {
        val parsed =
            parseStatementImport(
                "broker.ofx",
                "<OFX><BANKTRANLIST><STMTTRN><DTPOSTED>20261104<TRNAMT>-100.000<FITID>b-1<NAME>Fund" +
                    "<STMTTRN><DTPOSTED>20261105<TRNAMT>12,50<FITID>b-2<NAME>Interest</STMTTRN></BANKTRANLIST></OFX>",
                numberFormat = "dot-comma",
            )

        assertEquals(listOf(-10_000L, 1_250L), parsed.transactions.map { it.amountMinor })
        assertEquals(10_000L, parseOfxAmount("100", 2))
        assertEquals(300L, parseOfxAmount("+3.", 2))
        assertEquals(-50L, parseOfxAmount("-.5", 2))
        assertFailsWith<StatementImportParseException> { parseOfxAmount("1,000.00", 2) }
        assertFailsWith<StatementImportParseException> { parseOfxAmount("-", 2) }
        assertFailsWith<StatementImportParseException> { parseOfxAmount("1.5", 0) }
    }

    @Test
    fun qifCategoryClassAndMemorizedListsAreNotTransactions() {
        val parsed =
            parseStatementImport(
                "with-lists.qif",
                """
                !Type:Cat
                NGroceries
                DFood
                E
                ^
                !Type:Class
                NHome
                DHousehold
                ^
                !Type:Bank
                D11/01/2026
                T-4.00
                PCafe
                ^
                !Type:Memorized
                KC
                T-9.00
                PGym
                ^
                """.trimIndent() + "\n",
            )

        assertEquals(0, parsed.skippedRows)
        assertEquals(null, parsed.firstSkippedReason)
        assertEquals(listOf("Cafe"), parsed.transactions.map { it.payeeName })
    }
}
