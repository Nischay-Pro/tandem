package app.tandemforactual.ui.core.importing

import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.ui.core.session.requiredStatementItems
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementRecognitionTest {
    @Test
    fun aRepeatedCsvIsRecognisedByDateAmountAndPayeeCountingRepeats() {
        val coffee = row("2026-11-03", -320, "PRET A MANGER  LONDON")
        val rows = listOf(coffee, coffee, coffee, row("2026-11-05", -900, "Gym"))
        val ledger =
            listOf(
                ledger("a", "2026-11-03", -320, "Pret a Manger London"),
                ledger("b", "2026-11-03", -320, "pret a manger london", importedId = "bank-1"),
                ledger("gym", "2026-11-05", -900, "Gym", cleared = false),
            )

        val review = reviewStatement(rows, ledger)

        assertEquals(
            listOf(StatementRowStatus.IMPORTED, StatementRowStatus.IMPORTED, StatementRowStatus.DUPLICATE, StatementRowStatus.MATCHED),
            review.rows.map { it.status },
        )
        assertEquals(setOf("a", "b"), review.rows.mapNotNull { it.existing?.id }.toSet())
    }

    @Test
    fun aRowMatchedToATransactionAFewDaysOffIsRecognisedAfterExactDates() {
        val rows = listOf(row("2026-11-03", -320, "Pret"), row("2026-11-10", -320, "Pret"), row("2026-11-20", -1, "End"))
        val ledger = listOf(ledger("moved", "2026-11-05", -320, "Pret"), ledger("exact", "2026-11-10", -320, "Pret"))

        val review = reviewStatement(rows, ledger)

        assertEquals(listOf("moved", "exact", null), review.rows.map { it.existing?.id })
    }

    @Test
    fun aFileStartingJustAfterTheLastOneNeverSkipsOrPairsANewPurchaseByItself() {
        val review = reviewStatement(listOf(row("2026-11-04", -320, "Pret")), listOf(ledger("before", "2026-11-03", -320, "Pret")))
        assertEquals(StatementRowStatus.CHOOSE, review.rows.single().status)
        assertEquals(StatementRowAction.Later, review.rows.single().defaultAction())

        val bank = row("2026-11-04", -320, "Pret", fitId = "2")
        val otherId = reviewStatement(listOf(bank), listOf(ledger("before", "2026-11-03", -320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.CHOOSE, otherId.rows.single().status)

        val byHand = ledger("typed", "2026-11-03", -320, null, importedId = "tandem:00000000-0000-4000-8000-000000000001")
        assertEquals(StatementRowStatus.MATCHED, reviewStatement(listOf(bank), listOf(byHand)).rows.single().status)
    }

    @Test
    fun aReusedFitIdNeedsTheSameAmountNearby() {
        val row = row("2026-11-04", -320, "Pret", fitId = "1")
        assertEquals(StatementRowStatus.NEW, status(row, ledger("t", "2026-11-04", -900, "Gym", importedId = "1")))
        assertEquals(StatementRowStatus.NEW, status(row, ledger("t", "2026-10-10", -320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.IMPORTED, status(row, ledger("t", "2026-11-06", -320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.IMPORTED, status(row, ledger("reversed", "2026-11-04", 320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.NEW, status(row, ledger("refund", "2026-11-05", 320, "Pret", importedId = "1")))
    }

    @Test
    fun aRowAnEarlierVersionImportedGetsItsFitIdUnlessItIsReconciled() {
        val row = row("2026-11-04", -320, "Pret", fitId = "1")
        val hashed = ledger("t", "2026-10-20", -320, "Pret", importedId = row.hashId)
        val review = reviewStatement(listOf(row), listOf(hashed))
        assertEquals(StatementRowStatus.MATCHED, review.rows.single().status)
        val sent = review.applyItems(review.defaultActions()).single()
        assertEquals("t" to "1", sent.matchId to sent.importedId)

        val emptiedRow = ledger("a", "2026-11-04", -320, "Pret")
        val emptied = reviewStatement(listOf(row, row), listOf(emptiedRow, emptiedRow.copy(id = "b")))
        assertEquals(setOf("a", "b"), emptied.applyItems(emptied.defaultActions()).map { it.matchId }.toSet())

        assertEquals(StatementRowStatus.IMPORTED, status(row, hashed.copy(reconciled = true)))
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret"), hashed.copy(date = "2026-11-04")))
    }

    @Test
    fun anImportMadeInActualFirstIsRecognised() {
        val fromOfx = ledger("t", "2026-11-04", -320, "PRET", importedId = "1")
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret", fitId = "1"), fromOfx))
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret"), fromOfx))
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret"), fromOfx.copy(importedId = null)))
    }

    @Test
    fun datesThatCannotBeReadAreNeverRecognisedAsNear() {
        assertEquals(StatementRowStatus.NEW, status(row("soon", -320, "Pret"), ledger("t", "2026-11-04", -320, "Pret")))
        assertEquals(StatementRowStatus.NEW, status(row("2026-11-04", -320, "Pret"), ledger("t", "soon", -320, "Pret")))
    }

    @Test
    fun queuedRowsWithoutTheBanksIdAreStillSent() {
        val payload =
            """{"transactions":[{"date":"2026-11-04","amountMinor":-320,"payeeName":"Pret"},""" +
                """{"date":"2026-11-04","amountMinor":-320,"payeeName":"Pret","importedId":"tandem-import-0123456789abcdef-1"},""" +
                """{"date":"2026-11-04","amountMinor":-320,"payeeName":"Pret","importedId":"fit-1"}]}"""
        assertEquals(
            listOf(null, null, "fit-1"),
            Json
                .parseToJsonElement(payload)
                .jsonObject
                .requiredStatementItems()
                .map { it.importedId },
        )
    }

    @Test
    fun aFitIdIsReadAsActualReadsIt() {
        val long = "9".repeat(250)
        assertEquals(long, fitId("<FITID> $long \n<NAME>Pret"))
        assertEquals("A&amp;B", fitId("<FITID>A&amp;B<NAME>Pret"))
        assertEquals("A&B", fitId("<FITID>A&amp;B</FITID><NAME>Pret</NAME>", closed = true))
        assertNull(fitId("<FITID> \n<NAME>Pret"))
    }

    @Test
    fun anOfxFileIsXmlOnlyWithEveryTagClosed() {
        assertTrue(isWellFormedOfx("""<?xml version="1.0"?><OFX><A>1</A><B/></OFX>"""))
        assertFalse(isWellFormedOfx("<OFX><A>1<B>2</B></OFX>"))
        assertFalse(isWellFormedOfx("<OFX><A>1</A>"))
        assertFalse(isWellFormedOfx("<OFX><A>AT&T</A></OFX>"))
    }

    private fun fitId(
        fields: String,
        closed: Boolean = false,
    ): String? {
        val amount = if (closed) "<DTPOSTED>20261104</DTPOSTED><TRNAMT>-3.20</TRNAMT>" else "<DTPOSTED>20261104<TRNAMT>-3.20"
        val file = "<OFX><BANKTRANLIST><STMTTRN>$amount$fields</STMTTRN></BANKTRANLIST></OFX>"
        return parseStatementImport("bank.ofx", file).transactions.single().savedId
    }

    private fun status(
        row: StatementImportDraft,
        transaction: StatementLedgerTransaction,
    ) = reviewStatement(listOf(row), listOf(transaction)).rows.single().status

    private fun row(
        date: String,
        amount: Long,
        payee: String,
        fitId: String? = null,
    ) = StatementImportDraft(date, amount, payee, null, "tandem-import-0123456789abcdef-1", fitId, savedId = fitId)

    private fun ledger(
        id: String,
        date: String,
        amount: Long,
        importedPayee: String?,
        importedId: String? = null,
        cleared: Boolean = true,
    ) = StatementLedgerTransaction(id, date, amount, null, importedPayee, null, importedId, cleared, reconciled = false)
}
