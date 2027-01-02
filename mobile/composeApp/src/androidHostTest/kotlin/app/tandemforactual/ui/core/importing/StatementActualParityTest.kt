package app.tandemforactual.ui.core.importing

import kotlin.test.Test
import kotlin.test.assertEquals

/** Actual 27.1's own test cases for file imports it fixed (`qif2json.test.ts`, `ofx2json.test.ts`). */
class StatementActualParityTest {
    private fun rows(contents: String) =
        parseStatementImport("statement", contents).transactions.map { Triple(it.date, it.amountMinor, it.payeeName) }

    @Test
    fun readsAQifFileWithCrlfEndingsAndBlankLines() {
        val qif =
            listOf("!Type:Bank", "D01/02/2026", "T-12.50", "PCoffee Shop", "^", "", "D01/03/2026", "T1,200.00", "PSalary", "^", "")
                .joinToString("\r\n")

        assertEquals(
            listOf(Triple("2026-01-02", -1_250L, "Coffee Shop"), Triple("2026-01-03", 120_000L, "Salary")),
            rows(qif),
        )
    }

    @Test
    fun ignoresQifLinesOfOnlySpaces() {
        assertEquals(
            listOf(Triple("2026-01-02", 500L, "Imported transaction")),
            rows(listOf("!Type:Bank", "  ", "D01/02/2026", "\t", "T5.00", "^").joinToString("\n")),
        )
    }

    @Test
    fun readsQuickenQifTransactionsWithUBesideT() {
        val qif =
            """
            !Type:Bank
            D3/ 1'18
            U-50.00
            T-50.00
            CX
            PShop
            LFood
            ^
            D03/01/2026
            T-50.00
            U-50.0000
            PShop
            ^
            """.trimIndent()

        assertEquals(
            listOf(Triple("2018-03-01", -5_000L, "Shop"), Triple("2026-03-01", -5_000L, "Shop")),
            rows(qif),
        )
    }

    private fun investmentOfx(vararg types: String) =
        (
            listOf(
                "OFXHEADER:100",
                "DATA:OFXSGML",
                "VERSION:102",
                "ENCODING:USASCII",
                "CHARSET:1252",
                "",
                "<OFX><INVSTMTMSGSRSV1><INVSTMTTRNRS><TRNUID>0<INVSTMTRS><DTASOF>20260301<CURDEF>USD" +
                    "<INVTRANLIST><DTSTART>20260201<DTEND>20260301",
            ) +
                types.mapIndexed { index, type ->
                    "<INVBANKTRAN><STMTTRN><TRNTYPE>$type<DTPOSTED>2026020${index + 1}120000<TRNAMT>${index + 1}0.00" +
                        "<FITID>fit-$index<NAME>Cash $index</STMTTRN><SUBACCTFUND>CASH</INVBANKTRAN>"
                } +
                "</INVTRANLIST></INVSTMTRS></INVSTMTTRNRS></INVSTMTMSGSRSV1></OFX>"
        ).joinToString("\n")

    @Test
    fun readsAnInvestmentStatementWithASingleCashTransaction() {
        val only = parseStatementImport("invest.ofx", investmentOfx("CREDIT")).transactions.single()

        assertEquals(Triple("2026-02-01", 1_000L, "Cash 0"), Triple(only.date, only.amountMinor, only.payeeName))
        assertEquals("fit-0", only.savedId)
    }

    @Test
    fun readsAnInvestmentStatementWithSeveralCashTransactions() {
        val all = parseStatementImport("invest.qfx", investmentOfx("CREDIT", "DEBIT")).transactions

        assertEquals(listOf("fit-0", "fit-1"), all.map { it.savedId })
    }
}
