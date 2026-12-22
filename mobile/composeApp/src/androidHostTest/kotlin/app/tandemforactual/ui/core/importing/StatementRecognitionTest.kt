package app.tandemforactual.ui.core.importing

import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.requiredStatementItems
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_explain_may_be_another
import app.tandemforactual.ui.generated.resources.accounts_import_explain_other_amount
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
        val rows =
            listOf(
                row("2026-11-03", -320, "Pret"),
                row("2026-11-10", -320, "Pret"),
                row("2026-11-20", -1, "End"),
                row("2026-10-20", -1, "Start"),
            )
        val ledger = listOf(ledger("moved", "2026-11-05", -320, "Pret"), ledger("exact", "2026-11-10", -320, "Pret"))

        val review = reviewStatement(rows, ledger)

        assertEquals(listOf("moved", "exact", null, null), review.rows.map { it.existing?.id })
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
    fun aRowWithAnotherFitIdInsideTheFileIsLeftForThePersonUnlessBankSyncGaveIt() {
        val rows = listOf(row("2026-11-04", -320, "Pret", fitId = "2"), row("2026-10-01", -1, "Start"), row("2026-12-01", -2, "End"))
        val first = ledger("first", "2026-11-04", -320, "Pret", importedId = "1")

        val review = reviewStatement(rows, listOf(first))
        assertEquals(StatementRowStatus.CHOOSE, review.rows.first().status)
        assertEquals(
            uiText(Res.string.accounts_import_explain_may_be_another),
            review.explanation(review.rows.first(), Long::toString),
        )
        assertTrue(review.applyItems(review.defaultActions()).none { it.matchId != null })
        assertEquals(StatementRowStatus.MATCHED, reviewStatement(rows, listOf(first.copy(bankSynced = true))).rows.first().status)
    }

    @Test
    fun aRowAFewDaysOffNearEitherEndOfTheFileIsLeftForThePerson() {
        val november = listOf(row("2026-11-01", -1, "Start"), row("2026-11-30", -2, "End"))
        listOf(null, "9").forEach { fitId ->
            val late = november + row("2026-11-26", -320, "Pret", fitId)
            assertEquals(
                StatementRowStatus.CHOOSE,
                reviewStatement(late, listOf(ledger("t", "2026-11-28", -320, "Pret"))).rows.last().status,
            )
            val early = november + row("2026-11-05", -320, "Pret", fitId)
            assertEquals(
                StatementRowStatus.CHOOSE,
                reviewStatement(early, listOf(ledger("t", "2026-11-03", -320, "Pret"))).rows.last().status,
            )
        }
        val exact = november + row("2026-11-28", -320, "Pret")
        assertEquals(
            StatementRowStatus.IMPORTED,
            reviewStatement(exact, listOf(ledger("t", "2026-11-28", -320, "Pret"))).rows.last().status,
        )
    }

    @Test
    fun aShortFileReadBeforeOnThisDeviceIsRecognisedByTheDatesItGave() {
        val rows = listOf(row("2026-11-03", -320, "PRET"), row("2026-11-05", -900, "Gym"))
        val typed =
            listOf(
                ledger("coffee", "2026-11-01", -320, "Pret", fileDate = "2026-11-03"),
                ledger("gym", "2026-11-04", -900, "Gym", fileDate = "2026-11-05"),
            )
        assertEquals(listOf("coffee", "gym"), reviewStatement(rows, typed).rows.map { it.existing?.id })
        assertTrue(reviewStatement(rows, typed).repeatedStatement)
    }

    @Test
    fun aTransactionReadFromAnotherDateIsNeverTakenForThisRow() {
        val row = row("2026-11-28", -320, "Pret")
        val typed = ledger("t", "2026-11-28", -320, "Pret", fileDate = "2026-12-02")
        assertEquals(StatementRowStatus.CHOOSE, status(row, typed))
        assertEquals(StatementRowStatus.CHOOSE, status(row, typed.copy(importedPayee = null)))
    }

    @Test
    fun aFilesFirstAndLastDaysMayLackAnEarlierRow() {
        val days = listOf(row("2026-11-04", -1, "Start"), row("2026-11-20", -2, "End"))

        fun review(
            date: String,
            transaction: StatementLedgerTransaction,
        ) = reviewStatement(days + row(date, -320, "Pret"), listOf(transaction)).rows.last().status

        val cafe = ledger("t", "2026-11-04", -320, "Cafe", fileDate = "2026-11-04")
        assertEquals(StatementRowStatus.CHOOSE, review("2026-11-06", cafe))
        assertEquals(StatementRowStatus.CHOOSE, review("2026-11-18", cafe.copy(date = "2026-11-20", fileDate = "2026-11-20")))
        assertEquals(StatementRowStatus.MATCHED, review("2026-11-06", cafe.copy(date = "2026-11-05", fileDate = "2026-11-05")))

        val undated = ledger("t", "2026-11-04", -320, "Cafe")
        assertEquals(StatementRowStatus.CHOOSE, review("2026-11-04", undated))
        assertEquals(StatementRowStatus.CHOOSE, review("2026-11-20", undated.copy(date = "2026-11-20")))
        assertEquals(StatementRowStatus.MATCHED, review("2026-11-05", undated.copy(date = "2026-11-05")))
    }

    @Test
    fun oneDayAndOneWeekFilesOnlyAskAboutAnEarlierImport() {
        listOf(listOf("2026-11-04", "2026-11-04"), listOf("2026-11-02", "2026-11-08")).forEach { (first, last) ->
            val rows = listOf(row(first, -320, "Pret"), row(last, -900, "Gym"))
            val typed =
                listOf(
                    ledger("a", "2026-11-03", -320, null, cleared = false),
                    ledger("b", "2026-11-07", -900, "Gym", cleared = false),
                )
            assertEquals(
                listOf(StatementRowStatus.MATCHED, StatementRowStatus.MATCHED),
                reviewStatement(rows, typed).rows.map { it.status },
            )
            val read =
                listOf(
                    typed[0].copy(cleared = true, fileDate = first, fileAmountMinor = -320, filePayee = "Pret"),
                    typed[1].copy(cleared = true, fileDate = last, fileAmountMinor = -900, filePayee = "Gym"),
                )
            assertEquals(
                listOf(StatementRowStatus.IMPORTED, StatementRowStatus.IMPORTED),
                reviewStatement(rows, read).rows.map { it.status },
            )
        }
    }

    @Test
    fun aCorrectedAmountIsRecognisedByWhatTheFileSaid() {
        val corrected = ledger("t", "2026-11-04", -320, "Pret", fileDate = "2026-11-04").copy(amountMinor = -350)
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret"), corrected))
        val fromOfx = corrected.copy(importedId = "1", filePayee = "Pret pending", date = "2026-10-01")
        assertEquals(StatementRowStatus.IMPORTED, status(row("2026-11-04", -320, "Pret", fitId = "1"), fromOfx))
        assertEquals(StatementRowStatus.CHOOSE, status(row("2026-11-04", -350, "Pret"), corrected))
    }

    @Test
    fun aFitIdUsedForOtherPurchasesProvesNoDuplicate() {
        val same = row("2026-11-04", -320, "Pret", fitId = "1")
        assertTrue(reviewStatement(listOf(same, same), emptyList()).rows.last().provenDuplicate)
        val reused = reviewStatement(listOf(same, same.copy(amountMinor = -900), same), emptyList()).rows.last()
        assertFalse(reused.provenDuplicate)
        assertEquals(StatementRowAction.Later, reused.defaultAction())
    }

    @Test
    fun aReusedFitIdNeedsTheSameAmountNearby() {
        val row = row("2026-11-04", -320, "Pret", fitId = "1")
        assertEquals(StatementRowStatus.NEW, status(row, ledger("t", "2026-11-05", -900, "Gym", importedId = "1")))
        assertEquals(StatementRowStatus.NEW, status(row, ledger("t", "2026-10-10", -320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.IMPORTED, status(row, ledger("t", "2026-11-06", -320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.IMPORTED, status(row, ledger("reversed", "2026-11-04", 320, "Pret", importedId = "1")))
        assertEquals(StatementRowStatus.NEW, status(row, ledger("refund", "2026-11-05", 320, "Pret", importedId = "1")))
    }

    @Test
    fun aFitIdAndDateWithAnotherAmountIsLeftForThePersonWithoutTheFilesAmount() {
        val row = row("2026-11-04", -320, "Pret", fitId = "1")
        val corrected = ledger("t", "2026-11-04", -350, "Pret", importedId = "1")
        val review = reviewStatement(listOf(row), listOf(corrected))
        assertEquals(StatementRowStatus.CHOOSE, review.rows.single().status)
        assertEquals(StatementRowAction.Later, review.rows.single().defaultAction())
        assertEquals(uiText(Res.string.accounts_import_explain_other_amount), review.explanation(review.rows.single(), Long::toString))

        val reused = corrected.copy(fileDate = "2026-11-04", fileAmountMinor = -350, filePayee = "Pret")
        assertEquals(StatementRowStatus.NEW, status(row, reused))
        assertEquals(StatementRowStatus.NEW, status(row("2026-11-04", -320, "Pret"), corrected))
    }

    @Test
    fun aFileReadWithItsSignsReversedIsRecognisedByTheAmountsItWrote() {
        val written = StatementParseResult(listOf(row("2026-11-04", 320, "Pret")), skippedRows = 0)
        val reversed = written.withFlippedSigns()
        assertEquals(-320L to 320L, reversed.toStatementImportItems().single().let { it.amountMinor to it.fileAmountMinor })

        val spent = ledger("t", "2026-11-04", -320, "Pret", fileDate = "2026-11-04").copy(fileAmountMinor = 320)
        listOf(written, reversed).forEach {
            assertEquals(StatementRowStatus.IMPORTED, reviewStatement(it.transactions, listOf(spent)).rows.single().status)
        }
        val refund = row("2026-11-04", -320, "Pret")
        assertEquals(StatementRowStatus.CHOOSE, status(refund, spent))
    }

    @Test
    fun aRowAnEarlierVersionImportedGetsItsFitIdUnlessItIsReconciled() {
        val row = row("2026-11-04", -320, "Pret", fitId = "1")
        val hashed = ledger("t", "2026-10-20", -320, "Pret", importedId = row.hashId)
        val review = reviewStatement(listOf(row), listOf(hashed))
        assertEquals(StatementRowStatus.MATCHED, review.rows.single().status)
        assertTrue(review.repeatedStatement)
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
                """{"date":"2026-11-04","amountMinor":-320,"payeeName":"Pret","importedId":"fit-1","fileAmountMinor":320}]}"""
        assertEquals(
            listOf(null to -320L, null to -320L, "fit-1" to 320L),
            Json
                .parseToJsonElement(payload)
                .jsonObject
                .requiredStatementItems()
                .map { it.importedId to it.fileAmountMinor },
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
        bankSynced: Boolean = false,
        fileDate: String? = null,
    ) = StatementLedgerTransaction(
        id,
        date,
        amount,
        null,
        importedPayee,
        null,
        importedId,
        cleared,
        reconciled = false,
        bankSynced,
        fileDate,
        fileAmountMinor = amount.takeIf { fileDate != null },
        filePayee = importedPayee.takeIf { fileDate != null },
    )
}
