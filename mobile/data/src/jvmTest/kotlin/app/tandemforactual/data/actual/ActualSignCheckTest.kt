package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ActualSignCheckTest {
    private val today = "2026-11-21"

    private fun samples(vararg amounts: Long) = amounts.map { SignSample(it, null) }

    @Test
    fun aCardWhoseImportsAreMostlyMoneyComingInLooksReversed() {
        assertEquals(
            SignVerdict(SignFlipReason.CARD_SPENDING_POSITIVE, 5, 4),
            SignCheck.verdict(samples(1_000, 2_000, 3_000, 4_000, -5_000), emptyList(), isCard = true),
        )
    }

    @Test
    fun ordinaryPaymentsAndRefundsOnACardDoNotLookReversed() {
        assertNull(SignCheck.verdict(samples(1_000, 2_000, 3_000, -4_000, -5_000), emptyList(), isCard = true))
    }

    @Test
    fun smallBatchesAreNeverJudged() {
        assertNull(SignCheck.verdict(samples(1_000, 2_000, 3_000, 4_000), emptyList(), isCard = true))
        assertNull(SignCheck.verdict(samples(1_000, 2_000, 3_000, 4_000, 0, 0), emptyList(), isCard = true))
    }

    @Test
    fun anAccountThatIsNotACardNeedsHistoryToLookReversed() {
        assertNull(SignCheck.verdict(samples(1_000, 2_000, 3_000, 4_000, 5_000), emptyList(), isCard = false))
    }

    @Test
    fun importsOppositeToThePayeesHandEnteredHistoryLookReversed() {
        val imported =
            listOf(
                SignSample(1_000, "market"),
                SignSample(2_000, "market"),
                SignSample(3_000, "bistro"),
                SignSample(-4_000, "power"),
                SignSample(-5_000, null),
            )
        val manual =
            listOf(
                SignSample(-900, "market"),
                SignSample(-1_100, "market"),
                SignSample(-3_100, "bistro"),
                SignSample(4_000, "power"),
                SignSample(100, "mixed"),
                SignSample(-100, "mixed"),
                SignSample(0, "zero"),
                SignSample(-50, null),
            )
        assertEquals(SignVerdict(SignFlipReason.OPPOSITE_TO_HISTORY, 4, 4), SignCheck.verdict(imported, manual, isCard = false))
    }

    @Test
    fun historyThatAgreesClearsACardEvenWhenMostImportsAreMoneyComingIn() {
        val imported = listOf(1_000L, 2_000L, 3_000L, 4_000L, 5_000L).map { SignSample(it, "refunds") }
        val manual = listOf(SignSample(700, "refunds"))
        assertNull(SignCheck.verdict(imported, manual, isCard = true))
        val split = imported.take(3).map { it.copy(amount = -it.amount) } + imported.drop(3)
        assertNull(SignCheck.verdict(split + SignSample(6_000, "refunds"), manual, isCard = true))
    }

    private class Fixture(
        val db: ActualDatabase,
        val edits: ActualBudgetEdits,
    ) {
        val check = ActualSignCheck(edits.writer) { "2026-11-21" }

        fun account(name: String) = db.first("SELECT id FROM accounts WHERE name = ? AND tombstone = 0", name)!!["id"] as String

        fun payee(name: String) = db.first("SELECT id FROM payees WHERE name = ? AND tombstone = 0", name)!!["id"] as String

        fun amount(id: String) = db.first("SELECT amount FROM v_transactions WHERE id = ?", id)!!["amount"]

        fun pref(id: String) = db.first("SELECT value FROM preferences WHERE id = ?", id)?.get("value")

        fun add(
            accountId: String,
            amount: Long,
            date: String,
            importedId: String?,
            payee: String? = null,
            reconciled: Boolean = false,
            synced: Boolean = false,
        ): String =
            ActualTransactions(edits.writer).insert(
                mapOf(
                    "account" to accountId,
                    "amount" to amount,
                    "date" to date,
                    "imported_id" to importedId,
                    "payee" to payee,
                    "reconciled" to reconciled,
                    "raw_synced_data" to "{}".takeIf { synced },
                ),
            )
    }

    private fun fixture(): Fixture {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file =
            File.createTempFile("signs", ".sqlite").apply {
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
    fun findsReversedCardImportsFlipsThemAndRemembersTheChoiceForFiles() {
        val f = fixture()
        val card = f.edits.createAccount("Rewards", false, null)
        val ids = (1..5).map { f.add(card, it * 1_000L, "2026-11-1$it", "tandem-import-$it") }
        f.add(card, 9_000, "2026-08-01", "tandem-import-old")
        f.add(card, 9_000, "2026-11-20", "tandem:00000000-0000-4000-8000-000000000001")
        f.add(card, 9_000, "2026-11-25", "tandem-import-future")
        assertNull(f.check.check(card, isCard = false))
        val finding = f.check.check(card, isCard = true)!!
        assertEquals(SignCheckFinding(card, SignVerdict(SignFlipReason.CARD_SPENDING_POSITIVE, 5, 5), ids, "2026-11-15"), finding)
        assertFalse(f.check.fileFlip(card, "csv"))

        assertEquals(SignFlipResult(5, false), f.edits.flipImportedSigns(card, finding.transactionIds, autoFlip = true))
        assertEquals(-1_000L, f.amount(ids.first()))
        assertEquals("true", f.pref("flip-amount-$card-csv"))
        assertEquals("true", f.pref("flip-amount-$card-qif"))
        assertNull(f.pref("sync-flip-amount-$card"))
        assertTrue(f.check.fileFlip(card, "qif"))
        assertNull(f.check.check(card, isCard = true))

        assertEquals(5, f.edits.flipImportedSigns(card, finding.transactionIds, autoFlip = false).reversed)
        assertEquals(1_000L, f.amount(ids.first()))
        assertEquals("false", f.pref("flip-amount-$card-csv"))
        f.edits.setFileImportFlip(card, "csv", true)
        assertTrue(f.check.fileFlip(card, "csv"))
        assertEquals(0, f.edits.flipImportedSigns(f.account("Checking"), finding.transactionIds, autoFlip = null).reversed)
    }

    @Test
    fun dismissingStopsAskingUntilNewerImportsLookReversed() {
        val f = fixture()
        val card = f.edits.createAccount("Travel", false, null)
        (1..5).forEach { f.add(card, it * 1_000L, "2026-11-0$it", "bank-$it") }
        val first = f.check.check(card, isCard = true)!!
        assertEquals("2026-11-05", first.newestDate)
        f.check.dismiss(card, first.newestDate)
        assertNull(f.check.check(card, isCard = true))
        val newer = (6..9).map { f.add(card, it * 1_000L, "2026-11-1$it", "bank-$it") }
        assertNull(f.check.check(card, isCard = true))
        val last = f.add(card, 10_000, "2026-11-20", "bank-10")
        assertEquals(newer + last, f.check.check(card, isCard = true)!!.transactionIds)
    }

    @Test
    fun checkingEveryAccountReturnsOnlyTheFlaggedOnes() {
        val f = fixture()
        val card = f.edits.createAccount("Rewards", false, null)
        (1..5).forEach { f.add(card, it * 1_000L, "2026-11-1$it", "bank-$it") }
        val checking = f.account("Checking")
        assertEquals(listOf(card), f.check.checkAll(mapOf(checking to false, card to true)).map { it.accountId })
        assertEquals(emptyList(), f.check.checkAll(mapOf(card to false)))
    }

    @Test
    fun reconciledTransfersAndSplitsAreLeftAlone() {
        val f = fixture()
        val card = f.edits.createAccount("Store card", false, null)
        val ids = (1..5).map { f.add(card, it * 1_000L, "2026-11-1$it", "bank-$it") }
        val reconciled = f.add(card, 6_000, "2026-11-16", "bank-6", reconciled = true)
        assertEquals(5, f.edits.flipImportedSigns(card, ids + reconciled, autoFlip = null).reversed)
        assertEquals(6_000L, f.amount(reconciled))
    }

    @Test
    fun aBankLinkedAccountSavesTheBankSyncSettingFromHandEnteredHistory() {
        val f = fixture()
        val checking = f.account("Checking")
        f.edits.linkBankAccount(checking, "simpleFin", "ACT-1", "sfin-bank", "Credit Union")
        val market = f.payee("Market")
        val bistro = f.payee("Bistro & Bar")
        f.add(checking, -2_500, "2026-10-01", null, market)
        f.add(checking, -3_500, "2026-10-02", null, bistro)
        val imported =
            listOf(
                f.add(checking, 2_400, "2026-11-10", "sf-1", market, synced = true),
                f.add(checking, 2_600, "2026-11-11", "sf-2", market, synced = true),
                f.add(checking, 3_600, "2026-11-12", "sf-3", bistro, synced = true),
                f.add(checking, 100, "2026-11-13", "sf-4", synced = true),
                f.add(checking, 200, "2026-11-14", "sf-5", synced = true),
            )
        val finding = f.check.check(checking, isCard = false)!!
        assertEquals(SignFlipReason.OPPOSITE_TO_HISTORY, finding.verdict.reason)
        assertTrue(finding.transactionIds.containsAll(imported))
        assertEquals(SignFlipResult(5, true), f.edits.flipImportedSigns(checking, imported, autoFlip = true))
        assertNull(f.pref("sync-flip-amount-$checking"))
        assertNull(f.pref("flip-amount-$checking-csv"))
    }

    @Test
    fun aFileWithoutIdsOnALinkedAccountIsCheckedAndNeverFlipsBankSync() {
        val f = fixture()
        val card = f.edits.createAccount("Linked card", false, null)
        f.edits.linkBankAccount(card, "simpleFin", "ACT-1", "sfin-bank", "Credit Union")
        val rows = (1..5).map { ImportRow("2026-11-1$it", it * 1_000L, "Shop $it", cleared = true) }
        val ids = f.edits.importTransactions(card, rows, reviewed = true).added

        val finding = f.check.check(card, isCard = true)!!
        assertEquals(ids.toSet(), finding.transactionIds.toSet())
        assertEquals(SignFlipResult(5, false), f.edits.flipImportedSigns(card, ids, autoFlip = true))
        assertEquals("true", f.pref("flip-amount-$card-csv"))

        fun fileAmount() = ActualImport(f.edits.writer).ledger(card, "2026-11-11", "2026-11-11").single().fileAmount
        assertEquals(-1_000L, fileAmount())
        f.edits.flipImportedSigns(card, ids, autoFlip = true)
        assertEquals(-1_000L, fileAmount())
        f.edits.flipImportedSigns(card, ids, autoFlip = false)
        assertEquals(1_000L, fileAmount())
    }
}
