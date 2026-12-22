package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class ActualCardPaymentsTest {
    private val today = "2026-11-21"

    private class Fixture(
        val db: ActualDatabase,
        val edits: ActualBudgetEdits,
    ) {
        val payments = ActualCardPayments(edits.writer)

        fun account(name: String) = db.first("SELECT id FROM accounts WHERE name = ? AND tombstone = 0", name)!!["id"] as String

        fun payeeTo(accountId: String) = db.first("SELECT id FROM payees WHERE transfer_acct = ?", accountId)!!["id"] as String

        fun row(id: String) = db.first("SELECT * FROM v_transactions WHERE id = ?", id)!!

        fun count(
            accountId: String,
            amount: Long,
        ) = (
            db.first(
                "SELECT count(*) AS n FROM v_transactions WHERE account = ? AND amount = ?",
                accountId,
                amount,
            )!!["n"] as Number
        ).toLong()

        fun add(
            accountId: String,
            amount: Long,
            date: String,
            importedId: String?,
        ): String =
            ActualTransactions(edits.writer).insert(
                mapOf("account" to accountId, "amount" to amount, "date" to date, "imported_id" to importedId, "cleared" to true),
            )
    }

    private fun fixture(): Fixture {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file =
            File.createTempFile("cards", ".sqlite").apply {
                writeBytes(entries.getValue("db.sqlite"))
                deleteOnExit()
            }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        store.resetNode(clock)
        val server =
            SyncProtocol.decodeResponse(
                checkNotNull(javaClass.getResource("/actual/parity-envelope/sync-response.bin")).readBytes(),
            )
        runBlocking {
            ActualSyncEngine(
                store,
                { request -> SyncResponse(server.messages.filter { it.timestamp > request.since }, server.merkle) },
                "g",
                "f",
            ) { System.currentTimeMillis() }.fullSync(clock, null)
        }
        val writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
        return Fixture(db, ActualBudgetEdits(writer, { today }))
    }

    @Test
    fun aNewPaymentIsATransferPairWithNoCategory() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        val result = f.edits.payCard(CardPayment(card, checking, 12_345, today))
        val out = f.row(result.fundingTransactionId)
        val into = f.row(result.cardTransactionId)
        assertEquals(checking, out["account"])
        assertEquals(-12_345L, out["amount"])
        assertEquals(f.payeeTo(card), out["payee"])
        assertEquals(result.cardTransactionId, out["transfer_id"])
        assertEquals(card, into["account"])
        assertEquals(12_345L, into["amount"])
        assertEquals(f.payeeTo(checking), into["payee"])
        assertEquals(result.fundingTransactionId, into["transfer_id"])
        assertNull(out["category"])
        assertNull(into["category"])
        assertEquals(0L, out["cleared"])
        assertEquals(ActualDates.toInt(today), out["date"])
    }

    @Test
    fun aPaymentOnTheDueDateMatchesAroundThatDateAndIsDatedThen() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        val due = "2026-12-05"
        val scheduled = f.add(checking, -15_000, "2026-12-03", "bank-due")
        assertNull(f.payments.matches(card, checking, 15_000, today).funding)
        assertEquals(
            scheduled,
            f.payments
                .matches(card, checking, 15_000, due)
                .funding
                ?.id,
        )
        val result = f.edits.payCard(CardPayment(card, checking, 9_000, due))
        assertEquals(ActualDates.toInt(due), f.row(result.cardTransactionId)["date"])
        assertEquals(ActualDates.toInt(due), f.row(result.fundingTransactionId)["date"])
    }

    @Test
    fun matchesPreferAnImportedPaymentThenTheClosestDate() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        f.add(card, 23_456, "2026-11-20", null)
        f.add(card, 23_456, "2026-11-19", "tandem:00000000-0000-4000-8000-000000000001")
        f.add(card, 23_456, "2026-11-15", "bank-far")
        val near = f.add(card, 23_456, "2026-11-18", "bank-near")
        f.add(card, 23_456, "2026-11-01", "bank-old")
        f.add(card, 23_457, "2026-11-21", "bank-other")
        val matches = f.payments.matches(card, checking, 23_456, today)
        assertEquals(CardPaymentCandidate(near, card, "2026-11-18", 23_456, null, true), matches.card)
        assertNull(matches.funding)
        val withdrawal = f.add(checking, -23_456, "2026-11-22", "bank-out")
        assertEquals(
            withdrawal,
            f.payments
                .matches(card, checking, 23_456, today)
                .funding
                ?.id,
        )
        val manual = f.payments.matches(card, checking, 23_456, "2026-11-27")
        assertFalse(manual.card!!.imported)
    }

    @Test
    fun aPaymentReadFromAFileWithoutIdsCountsAsImported() {
        val f = fixture()
        val card = f.account("Credit card")
        val rows = listOf(ImportRow("2026-11-19", 23_456, "Payment", cleared = true))
        val id =
            f.edits
                .importTransactions(card, rows, reviewed = true)
                .added
                .single()
        f.add(card, 23_456, today, null)
        val match = f.payments.matches(card, f.account("Checking"), 23_456, today).card!!
        assertEquals(id to true, match.id to match.imported)
    }

    @Test
    fun anImportedCardPaymentBecomesTheTransferInsteadOfADuplicate() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        val imported = f.add(card, 34_567, "2026-11-20", "bank-1")
        val result = f.edits.payCard(CardPayment(card, checking, 34_567, today, cardMatchId = imported))
        assertEquals(imported, result.cardTransactionId)
        assertEquals(1L, f.count(card, 34_567))
        val out = f.row(result.fundingTransactionId)
        assertEquals(-34_567L, out["amount"])
        assertEquals(imported, out["transfer_id"])
        assertEquals(f.payeeTo(checking), f.row(imported)["payee"])
        assertEquals(result.fundingTransactionId, f.row(imported)["transfer_id"])
        assertNull(f.row(imported)["category"])
    }

    @Test
    fun anImportedWithdrawalBecomesTheTransferInsteadOfADuplicate() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        val imported = f.add(checking, -45_678, "2026-11-20", "bank-2")
        val result = f.edits.payCard(CardPayment(card, checking, 45_678, today, fundingMatchId = imported))
        assertEquals(imported, result.fundingTransactionId)
        assertEquals(1L, f.count(checking, -45_678))
        assertEquals(45_678L, f.row(result.cardTransactionId)["amount"])
        assertEquals(f.payeeTo(card), f.row(imported)["payee"])
    }

    @Test
    fun twoImportedHalvesAreLinkedToEachOther() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")
        val into = f.add(card, 56_789, "2026-11-20", "bank-in")
        val out = f.add(checking, -56_789, "2026-11-19", "bank-out")
        val result = f.edits.payCard(CardPayment(card, checking, 56_789, today, into, out))
        assertEquals(CardPaymentResult(into, out), result)
        assertEquals(1L, f.count(card, 56_789))
        assertEquals(1L, f.count(checking, -56_789))
        assertEquals(out, f.row(into)["transfer_id"])
        assertEquals(into, f.row(out)["transfer_id"])
        assertEquals(f.payeeTo(checking), f.row(into)["payee"])
        assertEquals(f.payeeTo(card), f.row(out)["payee"])
        assertEquals(ActualDates.toInt("2026-11-19"), f.row(out)["date"])
    }

    @Test
    fun refusesPaymentsActualWouldNotRecordAsATransfer() {
        val f = fixture()
        val card = f.account("Credit card")
        val checking = f.account("Checking")

        fun rejects(
            message: String,
            payment: CardPayment,
        ) = assertEquals(message, assertFailsWith<ActualEditException> { f.edits.payCard(payment) }.message)
        rejects("Choose open accounts in this budget", CardPayment("missing", checking, 100, today))
        rejects("Choose a different account to pay from", CardPayment(card, card, 100, today))
        rejects("Card payments move money between on-budget accounts", CardPayment(card, f.account("Brokerage"), 100, today))
        rejects("Enter an amount to pay", CardPayment(card, checking, 0, today))
        rejects("Enter an amount to pay", CardPayment(card, checking, MAX_BUDGET_AMOUNT_MINOR + 1, today))
        val wrongAmount = f.add(card, 100, today, "bank-3")
        rejects("That payment changed. Check it and try again", CardPayment(card, checking, 200, today, cardMatchId = wrongAmount))
        f.db.execute("UPDATE payees SET tombstone = 1 WHERE transfer_acct = ?", card)
        rejects("This account has no transfer payee", CardPayment(card, checking, 100, today))
        assertEquals(0L, f.count(checking, -100))
    }
}
