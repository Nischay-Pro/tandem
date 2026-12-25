package app.tandemforactual.ui.core.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatementColumnGuessTest {
    @Test
    fun aBookingTextColumnIsNeverThePayeeSoThePurposeIs() {
        val statement =
            """
            Buchungstag;Buchungstext;Verwendungszweck;Betrag
            01.09.2026;Lastschrift;dm-drogerie markt;-177,94
            02.09.2026;Lastschrift;ALDI SUED Eimsbuettel;-35,05
            03.09.2026;Gutschrift;Gehalt Arbeitgeber AG;2850,00
            """.trimIndent() + "\n"

        val mapping = inspectStatementCsv(statement).suggestedMapping
        val parsed = parseStatementImport("konto.csv", statement)

        assertEquals(StatementCsvColumnMapping(dateColumn = 0, amountColumn = 3, payeeColumn = 2), mapping)
        val payees = parsed.transactions.map { it.payeeName }
        assertEquals(listOf("dm-drogerie markt", "ALDI SUED Eimsbuettel", "Gehalt Arbeitgeber AG"), payees)
        assertEquals(listOf(null, null, null), parsed.transactions.map { it.notes })
        assertEquals(listOf(-17_794L, -3_505L, 285_000L), parsed.transactions.map { it.amountMinor })
    }

    @Test
    fun aPayeeColumnWinsOverBookingTextAndPurposeBecomesTheNote() {
        val headings =
            listOf(
                "Beguenstigter/Zahlungspflichtiger",
                "Begünstigter/Zahlungspflichtiger",
                "Auftraggeber/Empfänger",
                "Auftraggeber/Empfaenger",
                "Name Zahlungsbeteiligter",
                "Zahlungsempfänger",
                "Zahlungsempfaenger",
                "Empfänger",
                "Auftraggeber",
            )
        headings.forEach { heading ->
            val statement =
                """
                Buchungstag;Buchungstext;$heading;Verwendungszweck;Betrag
                05.10.2026;Lastschrift;Kindergarten Sonnenschein;Beitrag Oktober;-94,30
                06.10.2026;Lastschrift;Stadtwerke Hamburg;Abschlag Strom;-61,00
                """.trimIndent() + "\n"

            val mapping = inspectStatementCsv(statement).suggestedMapping
            val parsed = parseStatementImport("konto.csv", statement)

            assertEquals(heading, 2, mapping.payeeColumn)
            assertEquals(heading, 3, mapping.notesColumn)
            assertEquals(heading, listOf("Kindergarten Sonnenschein", "Stadtwerke Hamburg"), parsed.transactions.map { it.payeeName })
            assertEquals(heading, listOf("Beitrag Oktober", "Abschlag Strom"), parsed.transactions.map { it.notes })
        }
    }

    @Test
    fun withoutAnyNamedPayeeTheTextColumnsOtherThanTheKindAreChosen() {
        val statement =
            """
            Date,Type,Currency,Merchant Details,Amount
            11/04/2026,Purchase,USD,Corner Market,-18.50
            11/05/2026,Purchase,USD,Pet Clinic,-64.00
            """.trimIndent() + "\n"

        assertEquals(3, inspectStatementCsv(statement).suggestedMapping.payeeColumn)
        assertEquals(listOf("Corner Market", "Pet Clinic"), parseStatementImport("card.csv", statement).transactions.map { it.payeeName })
    }

    @Test
    fun aKindColumnStillServesWhenItIsTheOnlyTextLeft() {
        val statement =
            """
            Date,Type,Amount
            11/04/2026,Purchase,-18.50
            11/05/2026,Refund,64.00
            """.trimIndent() + "\n"

        assertEquals(1, inspectStatementCsv(statement).suggestedMapping.payeeColumn)
    }

    @Test
    fun englishHeadingsKeepTheirPayeeAndMemo() {
        val statement =
            """
            Date,Description,Memo,Amount
            11/04/2026,Corner Market,Groceries,-18.50
            """.trimIndent() + "\n"

        val mapping = inspectStatementCsv(statement).suggestedMapping

        assertEquals(1, mapping.payeeColumn)
        assertEquals(2, mapping.notesColumn)
        assertNull(inspectStatementCsv(statement).suggestedMapping.referenceColumn)
    }

    @Test
    fun ofxTransactionIdIsTheImportIdAndNeverPartOfTheNote() {
        val file =
            """
            OFXHEADER:100
            DATA:OFXSGML
            VERSION:102

            <OFX>
            <BANKMSGSRSV1>
            <STMTTRNRS>
            <STMTRS>
            <CURDEF>EUR
            <BANKTRANLIST>
            <STMTTRN>
            <TRNTYPE>DEBIT
            <DTPOSTED>20261001
            <TRNAMT>-94.30
            <FITID>deofx000
            <NAME>Kindergarten Sonnenschein
            </STMTTRN>
            </BANKTRANLIST>
            </STMTRS>
            </STMTTRNRS>
            </BANKMSGSRSV1>
            </OFX>
            """.trimIndent() + "\n"

        val row = parseStatementImport("konto.ofx", file).transactions.single()

        assertEquals("Kindergarten Sonnenschein", row.payeeName)
        assertNull(row.notes)
        assertEquals("deofx000", row.savedId)
    }

    @Test
    fun theDateOrderShownIsTheOneTheFileWasReadWith() {
        val dotted =
            """
            !Type:Bank
            D01.11.2026
            T-56,43
            PBäckerei Schmidt
            ^
            D02.11.2026
            T-135,04
            PALDI SUED Eimsbuettel
            ^
            """.trimIndent() + "\n"
        val dayFirst = parseStatementImport("konto.qif", dotted, dateOrder = StatementDateOrder.MONTH_DAY_YEAR, numberFormat = "dot-comma")
        val unclear = parseStatementImport("konto.qif", dotted.replace(".", "/"), dateOrder = StatementDateOrder.MONTH_DAY_YEAR)

        assertEquals(StatementDateOrder.DAY_MONTH_YEAR, dayFirst.dateOrder)
        assertEquals(StatementDateOrder.MONTH_DAY_YEAR, unclear.dateOrder)
    }

    @Test
    fun aCsvFileReportsItsDateOrderToo() {
        val statement =
            """
            Datum;Empfänger;Betrag
            13.11.2026;Stadtwerke Hamburg;-61,00
            """.trimIndent() + "\n"

        assertEquals(StatementDateOrder.DAY_MONTH_YEAR, parseStatementImport("konto.csv", statement).dateOrder)
    }
}
