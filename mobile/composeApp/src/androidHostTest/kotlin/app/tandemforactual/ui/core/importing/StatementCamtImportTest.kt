package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_ROWS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.decodeStatementBytes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_damaged
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The cases of Actual's `xmlcamt2json.test.ts` and the rules of its parser, on statements made here. */
class StatementCamtImportTest {
    private fun camt(entries: String) =
        """<?xml version="1.0" encoding="UTF-8"?>
<Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
  <BkToCstmrStmt><Stmt><Id>1</Id>$entries</Stmt></BkToCstmrStmt>
</Document>"""

    private fun entry(
        amount: String = "150.00",
        indicator: String = "DBIT",
        details: String = "",
        info: String = "",
        date: String = "<BookgDt><Dt>2026-03-02</Dt></BookgDt>",
        extra: String = "",
    ) = "<Ntry><Amt Ccy=\"EUR\">$amount</Amt><CdtDbtInd>$indicator</CdtDbtInd>$date$extra" +
        (if (info.isEmpty()) "" else "<AddtlNtryInf>$info</AddtlNtryInf>") +
        (if (details.isEmpty()) "" else "<NtryDtls>$details</NtryDtls>") +
        "</Ntry>"

    private fun payment(
        name: String,
        amount: String? = null,
        party: String = "Cdtr",
    ) = "<TxDtls>" +
        amount?.let { "<AmtDtls><TxAmt><Amt Ccy=\"EUR\">$it</Amt></TxAmt></AmtDtls>" }.orEmpty() +
        "<RltdPties><$party><Nm>$name</Nm></$party></RltdPties><RmtInf><Ustrd>Invoice</Ustrd><Ustrd>$name</Ustrd></RmtInf></TxDtls>"

    private fun parse(entries: String) = parseStatementImport("statement.xml", camt(entries))

    private fun rows(entries: String) = parse(entries).transactions.map { Triple(it.payeeName, it.amountMinor, it.notes) }

    @Test
    fun aBatchWhosePaymentsHaveNoAmountsIsOneTransaction() {
        assertEquals(
            listOf(Triple("Batch payment", -15_000L, null)),
            rows(entry(info = "Batch payment", details = payment("Alice") + payment("Bob"))),
        )
    }

    @Test
    fun aBatchWhosePaymentsHaveTheirOwnAmountsIsSplit() {
        assertEquals(
            listOf(Triple("Alice", -10_000L, "Invoice Alice"), Triple("Bob", -5_000L, "Invoice Bob")),
            rows(entry(details = payment("Alice", "100.00") + payment("Bob", "50.00"), extra = "<AcctSvcrRef>ref</AcctSvcrRef>")),
        )
    }

    @Test
    fun aBatchWithOnlySomeAmountsKeepsTheEntryTotal() {
        assertEquals(
            listOf(Triple("Batch payment", -15_000L, null)),
            rows(entry(info = "Batch payment", details = payment("Alice", "100.00") + payment("Bob"))),
        )
    }

    @Test
    fun anEntryWithAnUnreadableAmountOrNoDateIsSkipped() {
        val result =
            parse(
                entry(amount = "n/a", info = "Fee") + entry(amount = "12,5", info = "Comma") +
                    entry(date = "", info = "Undated") + entry(amount = "0.00", info = "Nothing") +
                    entry(amount = "1.005", info = "Kept"),
            )

        assertEquals(listOf("Kept"), result.transactions.map { it.payeeName })
        assertEquals(4, result.skippedRows)
        // As Actual's Math.round: -100.49999999999999 rounds to -100.
        assertEquals(-100L, result.transactions.single().amountMinor)
    }

    @Test
    fun readsPayeeNotesDateAndBankIdAsActualDoes() {
        val single =
            parse(
                entry(
                    indicator = "CRDT",
                    details = payment("Employer", party = "Dbtr"),
                    info = "Salary",
                    date = "<ValDt><DtTm>2026-03-05T10:00:00+01:00</DtTm></ValDt><BookgDt><Dt>2026-03-02</Dt></BookgDt>",
                    extra = "<AcctSvcrRef>bank-1</AcctSvcrRef>",
                ),
            ).transactions.single()

        assertEquals("2026-03-05", single.date)
        assertEquals(15_000L, single.amountMinor)
        assertEquals("Employer", single.payeeName)
        assertEquals("Invoice Employer", single.notes)
        assertEquals("bank-1", single.savedId)
        assertEquals("bank-1", single.bankId)
    }

    @Test
    fun fallsBackToTheEntryInformationAndReference() {
        assertEquals(
            listOf(
                Triple("Card fee", -100L, null),
                Triple("Imported transaction", -200L, "REF-9"),
                Triple("Shop", -300L, "Card 1"),
            ),
            rows(
                entry(amount = "1.00", info = "Card fee") +
                    entry(amount = "2.00", extra = "<NtryRef>REF-9</NtryRef>") +
                    entry(
                        amount = "3.00",
                        info = "Card 1",
                        details = "<TxDtls><RltdPties><Cdtr><Pty><Nm>Shop</Nm></Pty></Cdtr></RltdPties></TxDtls>",
                    ),
            ),
        )
    }

    @Test
    fun readsAPrefixedDocumentAndADeclaredLatinEncoding() {
        val xml =
            """<?xml version="1.0" encoding="ISO-8859-15"?><c:Document xmlns:c="urn:x"><c:Ntry><c:Amt>1.00</c:Amt>""" +
                """<c:BookgDt><c:Dt>2026-03-02</c:Dt></c:BookgDt><c:AddtlNtryInf>Müller X</c:AddtlNtryInf></c:Ntry></c:Document>"""
        val bytes = xml.map { it.code.toByte() }.toByteArray()
        bytes[bytes.indexOf('X'.code.toByte())] = 0xA4.toByte()

        val row = parseStatementImport("a.xml", decodeStatementBytes(bytes)).transactions.single()

        assertEquals("Müller €", row.payeeName)
        assertEquals(100L, row.amountMinor)
    }

    @Test
    fun aBrokenFileSaysItCouldNotBeRead() {
        val error = assertFailsWith<StatementImportParseException> { parse("<Ntry><Amt>1") }

        assertEquals(uiText(Res.string.accounts_import_damaged), error.text)
    }

    @Test
    fun stopsAtMoreRowsThanAnImportTakes() {
        val entries = entry(info = "Fee").repeat(MAX_STATEMENT_IMPORT_ROWS + 5)

        assertFailsWith<StatementImportParseException> { parse(entries) }
    }

    @Test
    fun stopsAtMorePaymentsThanAnImportTakes() {
        val details = (0..MAX_STATEMENT_IMPORT_ROWS + 5).joinToString("") { payment("Payee $it", "1.00") }

        assertFailsWith<StatementImportParseException> { parse(entry(details = details)) }
    }

    @Test
    fun aUtf8BomCamtFileIsDetectedAsCamt() {
        val bomXml = "\uFEFF" + camt(entry(info = "Coffee"))

        assertEquals(StatementFormat.CAMT, detectStatementFormat(bomXml, "statement.xml"))
    }
}
