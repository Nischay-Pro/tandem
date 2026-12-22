package app.tandemforactual.ui.core.importing

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.decodeStatementBytes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_amount_decimals
import app.tandemforactual.ui.generated.resources.accounts_import_amount_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_date_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_row_issue
import app.tandemforactual.ui.generated.resources.accounts_import_row_unreadable
import app.tandemforactual.ui.generated.resources.transactions_date_before_minimum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementImportTest {
    @Test
    fun previewSkipsStatementRowsBefore1995AndAllowsFarFutureDates() {
        val parsed =
            parseStatementImport(
                filename = "date-bounds.csv",
                contents =
                    """
                    Date,Payee,Amount
                    2036-11-10,Future bill,1.00
                    2036-11-11,Future,2.00
                    2062-03-04,Far future,3.00
                    1994-12-31,Too old,3.00
                    """.trimIndent() + "\n",
            )

        assertEquals(
            listOf("2036-11-10", "2036-11-11", "2062-03-04"),
            parsed.transactions.map { it.date },
        )
        assertEquals(1, parsed.skippedRows)
        assertEquals(
            uiText(Res.string.transactions_date_before_minimum, displayTransactionDate("1995-01-01")),
            parsed.firstSkippedReason,
        )
        assertEquals(
            parsed.transactions.map { it.date },
            parsed.toStatementImportItems().map { it.date },
        )
    }

    @Test
    fun statementPreviewAndImportItemsKeepTheSameMinorUnitsAcrossCurrencyScales() {
        val cases =
            listOf(
                Triple(
                    parseStatementImport(
                        "yen.csv",
                        "Date,Payee,Amount\n11/01/2026,Market,1500\n",
                        currencyFractionDigits = 0,
                        numberFormat = "comma-dot",
                    ),
                    displaySettings("JPY", "¥", 0),
                    listOf(150_000L),
                ),
                Triple(
                    parseStatementImport(
                        "dollar.csv",
                        "Date,Payee,Amount\n11/01/2026,Market,12.34\n",
                        currencyFractionDigits = 2,
                        numberFormat = "comma-dot",
                    ),
                    displaySettings("USD", "$", 2),
                    listOf(1_234L),
                ),
                Triple(
                    parseStatementImport(
                        "dinar.csv",
                        "Date,Payee,Amount\n11/01/2026,Market,12.345\n",
                        currencyFractionDigits = 3,
                        numberFormat = "comma-dot",
                    ),
                    displaySettings("KWD", "KD", 3),
                    listOf(1_235L),
                ),
            )

        cases.forEach { (parsed, settings, expectedAmounts) ->
            val preview = parsed.transactions.map { row -> formatCurrency(row.amountMinor, settings) }
            val importItems = parsed.toStatementImportItems()

            assertEquals(expectedAmounts, parsed.transactions.map { it.amountMinor })
            assertEquals(parsed.transactions.map { it.amountMinor }, importItems.map { it.amountMinor })
            assertEquals(preview, importItems.map { formatCurrency(it.amountMinor, settings) })
        }
    }

    @Test
    fun parsesZeroDecimalCurrencyAndUsesTheSameAmountInThePreview() {
        val parsed =
            parseStatementImport(
                "yen.csv",
                """
                Date,Payee,Amount
                11/01/2026,Market,1500
                11/02/2026,Refund,"-2,500"
                """.trimIndent() + "\n",
                currencyFractionDigits = 0,
                numberFormat = "comma-dot",
            )

        assertEquals(listOf(150_000L, -250_000L), parsed.transactions.map { it.amountMinor })
        val yenSettings =
            BudgetDisplaySettings(
                currencyCode = "JPY",
                currencySymbol = "¥",
                currencyFractionDigits = 0,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
        assertEquals("¥1,500", formatCurrency(parsed.transactions.first().amountMinor, yenSettings))
    }

    @Test
    fun zeroDecimalCurrencyUsesTheConfiguredGroupingMarkAndRejectsTheDecimalMark() {
        val usFormatted =
            parseStatementImport(
                "yen-us-format.qif",
                """
                !Type:Bank
                D11/01/2026
                T1,234
                PMarket
                ^
                """.trimIndent() + "\n",
                currencyFractionDigits = 0,
                numberFormat = "comma-dot",
            )
        assertEquals(123_400L, usFormatted.transactions.single().amountMinor)

        val europeanFormatted =
            parseStatementImport(
                "yen-european-format.qif",
                """
                !Type:Bank
                D11/01/2026
                T1.234
                PMarket
                ^
                """.trimIndent() + "\n",
                currencyFractionDigits = 0,
                numberFormat = "dot-comma",
            )
        assertEquals(123_400L, europeanFormatted.transactions.single().amountMinor)

        assertThrows(StatementImportParseException::class.java) {
            parseStatementImport(
                "yen-us-decimal.qif",
                """
                !Type:Bank
                D11/01/2026
                T1.234
                PMarket
                ^
                """.trimIndent() + "\n",
                currencyFractionDigits = 0,
                numberFormat = "comma-dot",
            )
        }
        assertThrows(StatementImportParseException::class.java) {
            parseStatementImport(
                "yen-european-decimal.qif",
                """
                !Type:Bank
                D11/01/2026
                T1,234
                PMarket
                ^
                """.trimIndent() + "\n",
                currencyFractionDigits = 0,
                numberFormat = "dot-comma",
            )
        }
    }

    @Test
    fun parsesThreeDecimalAmountsInCsv() {
        val csv =
            parseStatementImport(
                "three-decimal.csv",
                """
                Date,Payee,Amount
                11/01/2026,Cafe,1.234
                11/02/2026,Market,-23.5
                """.trimIndent() + "\n",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
            )
        assertEquals(listOf(123L, -2_350L), csv.transactions.map { it.amountMinor })
        val threeDecimalSettings =
            BudgetDisplaySettings(
                currencyCode = "KWD",
                currencySymbol = "KD",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
        assertEquals("KD1.230", formatCurrency(csv.transactions.first().amountMinor, threeDecimalSettings))

        assertThrows(StatementImportParseException::class.java) {
            parseStatementImport(
                "grouped.csv",
                """
                Date,Payee,Amount
                11/01/2026,Market,"1,234"
                """.trimIndent() + "\n",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
            )
        }

        val european =
            parseStatementImport(
                "three-decimal-europe.csv",
                """
                Date;Payee;Amount
                11/01/2026;Market;1,234
                11/02/2026;Cafe;-2,5
                """.trimIndent() + "\n",
                currencyFractionDigits = 3,
                numberFormat = "dot-comma",
            )
        assertEquals(listOf(123L, -250L), european.transactions.map { it.amountMinor })
    }

    @Test
    fun parsesThreeDecimalAmountsInQifAndOfx() {
        val qif =
            parseStatementImport(
                "three-decimal.qif",
                """
                !Type:Bank
                D11/03/2026
                T-12.345
                PShop
                ^
                """.trimIndent() + "\n",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
            )
        assertEquals(-1_235L, qif.transactions.single().amountMinor)

        val ofx =
            parseStatementImport(
                "three-decimal.ofx",
                """<OFX><BANKTRANLIST><STMTTRN><DTPOSTED>20261104<TRNAMT>6.789<FITID>ofx-3<NAME>Shop</STMTTRN></BANKTRANLIST></OFX>""",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
            )
        assertEquals(679L, ofx.transactions.single().amountMinor)
    }

    @Test
    fun parsesCsvWithQuotedPayeesIdsAndDebitCreditColumns() {
        val parsed =
            parseStatementImport(
                "bank.csv",
                listOf(
                    "Date,Payee,Debit,Credit,FitId,Memo",
                    """11/01/2026,"Market, Main St.",12.34,,row-1,Groceries""",
                    """11/02/2026,Employer,,"2,500.00",row-2,Paycheck""",
                ).joinToString("\r\n", postfix = "\r\n"),
            )

        assertEquals(2, parsed.transactions.size)
        assertEquals(0, parsed.skippedRows)
        assertEquals("2026-11-01", parsed.transactions[0].date)
        assertEquals(-1_234L, parsed.transactions[0].amountMinor)
        assertEquals("Market, Main St.", parsed.transactions[0].payeeName)
        assertEquals("row-1", parsed.transactions[0].bankId)
        assertTrue(parsed.transactions.all { it.hashId.startsWith("tandem-import-") })
        assertEquals("2026-11-02", parsed.transactions[1].date)
        assertEquals(250_000L, parsed.transactions[1].amountMinor)
    }

    @Test
    fun inspectsCsvHeadersAndUsesAnExplicitColumnMappingForBankSpecificNames() {
        val statement =
            """
            Posted On,Details,Money Out,Money In,Transaction Trace,Extra
            11/04/2026,Corner Market,18.50,,ref-1,Groceries
            11/05/2026,Payroll,,2500.00,ref-2,Paycheck
            """.trimIndent() + "\n"
        val layout = inspectStatementCsv(statement)

        assertEquals(
            listOf("Posted On", "Details", "Money Out", "Money In", "Transaction Trace", "Extra"),
            layout.columns.map { it.name },
        )
        assertEquals(
            StatementCsvColumnMapping(dateColumn = 0, debitColumn = 2, creditColumn = 3, payeeColumn = 1),
            layout.suggestedMapping,
        )
        assertEquals(listOf(-1_850L, 250_000L), parseStatementImport("statement.csv", statement).transactions.map { it.amountMinor })

        val mapped =
            parseStatementImport(
                "statement.csv",
                statement,
                dateOrder = StatementDateOrder.MONTH_DAY_YEAR,
                csvMapping =
                    StatementCsvColumnMapping(
                        dateColumn = 0,
                        debitColumn = 2,
                        creditColumn = 3,
                        referenceColumn = 4,
                        payeeColumn = 1,
                        notesColumn = 5,
                    ),
            )

        assertEquals(listOf("2026-11-04", "2026-11-05"), mapped.transactions.map { it.date })
        assertEquals(listOf(-1_850L, 250_000L), mapped.transactions.map { it.amountMinor })
        assertEquals(listOf("ref-1", "ref-2"), mapped.transactions.map { it.bankId })
        assertTrue(mapped.transactions.none { it.hashId.startsWith("ref-") })
        assertEquals(listOf("Corner Market", "Payroll"), mapped.transactions.map { it.payeeName })
        assertEquals(listOf("Groceries", "Paycheck"), mapped.transactions.map { it.notes })
        assertEquals(mapped.transactions.map { it.amountMinor }, mapped.toStatementImportItems().map { it.amountMinor })
    }

    @Test
    fun allowsTheUserToMapACombinedAmountColumnAndDateFormat() {
        val parsed =
            parseStatementImport(
                "statement.csv",
                "Value Date,Transaction text,Debit/Credit Amount\n" +
                    "31/10/2026,Pet Clinic,-42.18\n",
                dateOrder = StatementDateOrder.DAY_MONTH_YEAR,
                csvMapping = StatementCsvColumnMapping(dateColumn = 0, amountColumn = 2, payeeColumn = 1),
            )

        assertEquals("2026-10-31", parsed.transactions.single().date)
        assertEquals(-4_218L, parsed.transactions.single().amountMinor)
        assertEquals("Pet Clinic", parsed.transactions.single().payeeName)
    }

    @Test
    fun remembersCsvMappingPerServerBudgetAndAccount() {
        val preference =
            StatementCsvMappingPreference(
                serverUrl = "https://budget.example.test",
                budgetId = "household",
                accountId = "checking",
                headers = listOf("Date", "Memo", "Payee", "Amount"),
                dateOrder = StatementDateOrder.DAY_MONTH_YEAR,
                columns =
                    StatementCsvColumnMapping(
                        dateColumn = 1,
                        amountColumn = 3,
                        referenceColumn = 0,
                        payeeColumn = 2,
                    ),
            )
        val otherAccount = preference.copy(accountId = "savings")
        val first = updateStatementCsvMappingPreference("", preference)
        val both = updateStatementCsvMappingPreference(first, otherAccount)

        assertEquals(listOf(preference, otherAccount), decodeStatementCsvMappingPreferences(both))
        assertEquals(
            preference,
            statementCsvMappingPreferenceFor(
                updateStatementCsvMappingPreference(both, preference),
                preference.serverUrl,
                preference.budgetId,
                preference.accountId,
                preference.headers,
            ),
        )
        assertEquals(
            null,
            statementCsvMappingPreferenceFor(
                both,
                "https://other.example.test",
                preference.budgetId,
                preference.accountId,
                preference.headers,
            ),
        )
        assertEquals(
            null,
            statementCsvMappingPreferenceFor(
                both,
                preference.serverUrl,
                preference.budgetId,
                preference.accountId,
                listOf("Reordered"),
            ),
        )
        assertEquals(emptyList<StatementCsvMappingPreference>(), decodeStatementCsvMappingPreferences("invalid"))
    }

    @Test
    fun handlesInternationalDatesAndEuropeanDecimalFormatting() {
        val parsed =
            parseStatementImport(
                "bank.csv",
                "Date;Description;Amount\n" +
                    "31/10/2026;Pet clinic;−1.234,56\n",
                dateOrder = StatementDateOrder.DAY_MONTH_YEAR,
            )

        assertEquals("2026-10-31", parsed.transactions.single().date)
        assertEquals(-123_456L, parsed.transactions.single().amountMinor)

        val withCurrencyCode =
            parseStatementImport(
                "bank.csv",
                """
                Date,Description,Amount
                10/31/2026,Household purchase,"CAD -1,234.56"
                """.trimIndent() + "\n",
            )
        assertEquals(-123_456L, withCurrencyCode.transactions.single().amountMinor)
    }

    @Test
    fun readsDottedMonthNameAndYearFirstDatesAndReportsTheExactBadDate() {
        val parsed =
            parseStatementImport(
                "dates.csv",
                """
                Date,Payee,Amount
                31.10.2026,Market,1.00
                03 Nov 2026,Transit,2.00
                "Nov 3, 2026",Cafe,3.00
                2026/11/04,Pharmacy,4.00
                """.trimIndent() + "\n",
                dateOrder = StatementDateOrder.DAY_MONTH_YEAR,
            )

        assertEquals(listOf("2026-10-31", "2026-11-03", "2026-11-03", "2026-11-04"), parsed.transactions.map { it.date })

        val error =
            assertThrows(StatementImportParseException::class.java) {
                parseStatementImport("bad-date.csv", "Date,Payee,Amount\nnot-a-date,Market,1.00\n")
            }
        assertEquals(
            uiText(Res.string.accounts_import_row_issue, 2, uiText(Res.string.accounts_import_date_unreadable, "not-a-date")),
            error.text,
        )
    }

    @Test
    fun repeatedReferenceValuesFallBackToDistinctStableImportIds() {
        val statement =
            """
            Date,Payee,Amount,Reference
            11/01/2026,Market,12.00,statement_1
            11/01/2026,Market,12.00,statement_1
            """.trimIndent() + "\n"
        val first = parseStatementImport("references.csv", statement).transactions.map { it.hashId }
        val retry = parseStatementImport("references.csv", statement).transactions.map { it.hashId }

        assertEquals(2, first.distinct().size)
        assertNotEquals("statement_1", first[0])
        assertEquals(first, retry)
    }

    @Test
    fun parsesDebitSuffixesAndSkipsAmbiguousThreeDigitDecimals() {
        val parsed =
            parseStatementImport(
                "amounts.csv",
                """
                Date,Payee,Amount
                11/01/2026,Market,"1,234.56-"
                11/02/2026,Pet Clinic,12.34 DR
                11/03/2026,Refund,12.34 CR
                11/04/2026,Unclear,12.345
                """.trimIndent() + "\n",
            )

        assertEquals(listOf(-123_456L, -1_234L, 1_234L), parsed.transactions.map { it.amountMinor })
        assertEquals(1, parsed.skippedRows)
        assertEquals(
            uiText(Res.string.accounts_import_row_issue, 5, uiText(Res.string.accounts_import_amount_decimals, "12.345")),
            parsed.firstSkippedReason,
        )
    }

    @Test
    fun reportsTheFirstBadStatementRowAndHowToCorrectItsAmount() {
        val parsed =
            parseStatementImport(
                "amounts.csv",
                """
                Date,Payee,Amount
                11/01/2026,Market,"1,2x"
                11/02/2026,Cafe,12.34
                """.trimIndent() + "\n",
            )

        assertEquals(1, parsed.skippedRows)
        assertEquals(
            uiText(Res.string.accounts_import_row_issue, 2, uiText(Res.string.accounts_import_amount_unreadable, "1,2x")),
            parsed.firstSkippedReason,
        )
    }

    @Test
    fun hidesUnexpectedParserDetailsBehindRowSpecificGuidance() {
        assertEquals(
            uiText(Res.string.accounts_import_row_issue, 12, uiText(Res.string.accounts_import_row_unreadable)),
            statementImportRowFailure(12, IllegalArgumentException("database stack trace: private detail")),
        )
    }

    @Test
    fun decodesWindows1252() {
        assertEquals("Café", decodeStatementBytes(byteArrayOf(67, 97, 102, 0xE9.toByte())))
        assertEquals("Café", decodeStatementBytes("Café".encodeToByteArray()))
    }

    @Test
    fun parsesQifAndOfxTransactions() {
        val qif =
            parseStatementImport(
                "account.qif",
                """
                !Type:Bank
                D11/03/2026
                T-42.18
                PCorner Market
                MGroceries
                ^
                """.trimIndent() + "\n",
            )
        assertEquals("2026-11-03", qif.transactions.single().date)
        assertEquals(-4_218L, qif.transactions.single().amountMinor)
        assertEquals("Corner Market", qif.transactions.single().payeeName)

        val ofx =
            parseStatementImport(
                "account.ofx",
                """<OFX><BANKTRANLIST><STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261104<TRNAMT>-18.50<FITID>ofx-1<NAME>Pet Clinic<MEMO>Medication</STMTTRN></BANKTRANLIST></OFX>""",
            )
        assertEquals("2026-11-04", ofx.transactions.single().date)
        assertEquals(-1_850L, ofx.transactions.single().amountMinor)
        assertEquals("ofx-1", ofx.transactions.single().bankId)
        assertNotEquals("ofx-1", ofx.transactions.single().hashId)
        assertEquals(listOf("ofx-1"), ofx.toStatementImportItems().map { it.importedId })
        assertEquals(listOf(null), qif.toStatementImportItems().map { it.importedId })
        assertEquals("Medication", ofx.transactions.single().notes)

        val qfx =
            parseStatementImport(
                "account.qfx",
                """<OFX><BANKTRANLIST><STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261104<TRNAMT>-18.50<FITID>qfx-1<NAME>Pet Clinic</STMTTRN></BANKTRANLIST></OFX>""",
            )
        assertEquals("2026-11-04", qfx.transactions.single().date)
        assertEquals(-1_850L, qfx.transactions.single().amountMinor)
        assertEquals("qfx-1", qfx.transactions.single().bankId)
    }

    @Test
    fun generatedIdsStayStableAcrossOverlappingStatementsAndIgnoreRowOrder() {
        val first =
            parseStatementImport(
                "first.csv",
                """
                Date,Amount,Payee
                11/01/2026,-12.00,Target
                11/02/2026,-5.00,Market
                11/02/2026,-5.00,Market
                """.trimIndent() + "\n",
            )
        val overlapping =
            parseStatementImport(
                "overlap.csv",
                """
                Date,Amount,Payee
                11/03/2026,-8.00,Coffee Shop
                11/02/2026,-5.00,Market
                11/01/2026,-12.00,Target
                11/02/2026,-5.00,Market
                """.trimIndent() + "\n",
            )

        val firstIds = first.transactions.associate { it.payeeName to it.hashId }
        val overlappingIds = overlapping.transactions.associate { it.payeeName to it.hashId }
        assertEquals(firstIds["Target"], overlappingIds["Target"])
        assertEquals(firstIds["Market"], overlappingIds["Market"])
        assertEquals(
            3,
            first.transactions
                .map { it.hashId }
                .distinct()
                .size,
        )
        assertEquals(
            4,
            overlapping.transactions
                .map { it.hashId }
                .distinct()
                .size,
        )
        assertEquals(
            first.transactions.filter { it.payeeName == "Market" }.map { it.hashId },
            overlapping.transactions.filter { it.payeeName == "Market" }.map { it.hashId },
        )
    }

    @Test
    fun rejectsUnknownFormatsAndAmbiguousCsvStructure() {
        assertThrows(StatementImportParseException::class.java) {
            parseStatementImport("statement.txt", "not a statement")
        }
        assertThrows(StatementImportParseException::class.java) {
            parseStatementImport("statement.csv", "Merchant,Amount\nMarket,12.00")
        }
    }

    @Test
    fun paymentTypeKeepsTheAmountSignSoCardPaymentsStayIncoming() {
        val parsed =
            parseStatementImport(
                "card.csv",
                """
                Date,Payee,Type,Amount
                11/01/2026,Thank you,Payment,500.00
                11/02/2026,Utility,Payment,-40.00
                11/03/2026,Market,Purchase,12.00
                """.trimIndent() + "\n",
            )

        assertEquals(listOf(50_000L, -4_000L, -1_200L), parsed.transactions.map { it.amountMinor })
    }

    private fun displaySettings(
        currencyCode: String,
        currencySymbol: String,
        currencyFractionDigits: Int,
    ) = BudgetDisplaySettings(
        currencyCode = currencyCode,
        currencySymbol = currencySymbol,
        currencyFractionDigits = currencyFractionDigits,
        numberFormat = "comma-dot",
        hideFraction = false,
        currencySymbolPosition = "before",
        currencySpaceBetweenAmountAndSymbol = false,
    )
}
