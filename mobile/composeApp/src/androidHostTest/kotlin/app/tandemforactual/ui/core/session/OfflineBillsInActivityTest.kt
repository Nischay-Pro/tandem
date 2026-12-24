package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.cancelQueuedScheduleAction
import app.tandemforactual.data.store.findTransactionPage
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.observeAccountBalances
import app.tandemforactual.data.store.observeSearchableTransactions
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.BALANCE_CURRENT_COLUMN
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.testMissingNames
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.core.state.liveAccountSummaries
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.postScheduleWithUndo
import app.tandemforactual.ui.core.ui.recordSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.feature.activity.SearchCounting
import app.tandemforactual.ui.feature.activity.buildSearchActivityRecords
import app.tandemforactual.ui.feature.activity.registerBalanceNow
import app.tandemforactual.ui.feature.activity.registerSteps
import app.tandemforactual.ui.feature.activity.runningBalances
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Bills posted while offline are waiting changes like any other: the Activity tab lists them and its notice counts them,
 * and the account page's register ends on the balance its header shows, for a plain, a split and a transfer bill alike.
 */
@RunWith(RobolectricTestRunner::class)
class OfflineBillsInActivityTest {
    private val rent = bill("s1", "Rent", "2026-11-25", -90_000)
    private val gym = bill("s2", "Gym", "2999-12-31", -90_000)
    private val savings = bill("s5", "Savings", "2026-11-26", -90_000)

    @Test
    fun theActivityListShowsTheBillsPostedOfflineLikeSearchAndTheAccountPageDo() =
        postedOffline { session, repository ->
            val stored = repository.findTransactionPage(BUDGET).map { it.recordId }.toSet()
            assertTrue(stored.size > 4, "$stored")
            assertEquals(
                stored,
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
            )
            assertEquals(stored, searchRows(repository, session).mapNotNull { it.recordId }.toSet())
        }

    @Test
    fun theWaitingNoticeCountsEachPostedBillAndItsRowsAreMarkedWaiting() =
        postedOffline { session, _ ->
            val operations = transactionSyncOperations(session.pendingWrites)
            assertEquals(3, operations.size)
            val bills = activityItems(session).filter { it.recordId != "t0" }
            assertTrue(bills.size > 3, "${bills.map { it.recordId }}")
            bills.forEach { assertNotNull(transactionSyncOperation(operations, it), "${it.recordId}") }
            val records = session.activity.activityTransactionRecords.toList()
            records.filter { it.recordId != "t0" }.forEach {
                assertNotNull(recordSyncOperation(operations, it, records), "detail of ${it.recordId}")
            }
            assertEquals(null, recordSyncOperation(operations, records.first { it.recordId == "t0" }, records))
            assertEquals(null, activityItems(session).first { it.recordId == "t0" }.let { transactionSyncOperation(operations, it) })
        }

    @Test
    fun theRegisterEndsOnTheBalanceTheAccountPageShowsForPlainSplitAndTransferBills() =
        postedOffline { session, repository ->
            val ledger = repository.observeAccountBalances(BUDGET).first()
            val accounts = liveAccountSummaries(session.accountRecords, ledgerBalances = ledger)
            val header = checkNotNull(accounts.first { it.id == "checking" }.balanceMinor)
            assertEquals(-1_000L - 270_000L, header)
            val storedBalance =
                session.accountRecords
                    .first { it.recordId == "checking" }
                    .recordBody()
                    ?.longValue(BALANCE_CURRENT_COLUMN)
            assertEquals(-1_000L, storedBalance)

            val search = searchRows(repository, session)
            val register =
                search
                    .filter { it.accountId == "checking" && it.splitPartIds == null }
                    .sortedWith(compareByDescending { it.dateIso })
            val balances = runningBalances(registerSteps(register, search), checkNotNull(registerBalanceNow(accounts, "checking")))
            assertEquals(header, balances.first())
            assertEquals(-1_000L, balances.last())
            assertEquals(register.size, balances.size)
        }

    @Test
    fun undoingAWaitingPostTakesItsRowsOutOfTheActivityList() =
        postedOffline { session, repository ->
            val notice = checkNotNull(session.transactions.undoNotice)
            session.transactions.runUndo(notice)
            val postedIds = repository.findTransactionPage(BUDGET).map { it.recordId }.toSet()
            assertEquals(
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
                postedIds,
            )
            assertEquals(5, postedIds.size)
            assertTrue(postedIds.none { it.endsWith("-transfer") })
        }

    @Test
    fun aRejectedOrDiscardedPostLeavesNoRowBehindInTheActivityList() =
        postedOffline { session, repository ->
            val posts = repository.readScheduleActionQueue().filter { it.action == "post" }
            repository.markScheduleActionRejected(posts[0].operationId, "invalid")
            session.schedules.refreshScheduleActionQueue(BUDGET)
            val afterReject = repository.findTransactionPage(BUDGET).map { it.recordId }.toSet()
            assertEquals(
                afterReject,
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
            )
            assertTrue(afterReject.size < 7, "$afterReject")

            session.conflicts.discardWrite(BUDGET, posts[1].operationId)
            val afterDiscard = repository.findTransactionPage(BUDGET).map { it.recordId }.toSet()
            assertEquals(
                afterDiscard,
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
            )
            assertTrue(afterDiscard.size < afterReject.size, "$afterReject $afterDiscard")
        }

    @Test
    fun theUndoButtonOfAWaitingPostTakesItsRowsOutOfTheActivityList() =
        postedOffline { session, repository ->
            val before = session.activity.activityTransactionRecords.size
            session.schedules.performScheduleActionStatusAction(repository.readScheduleActionQueue().first { it.action == "post" })
            withTimeout(10_000) {
                while (session.activity.activityTransactionRecords.size >= before) delay(50)
            }
            assertEquals(
                repository
                    .findTransactionPage(BUDGET)
                    .map { it.recordId }
                    .toSet(),
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
            )
        }

    @Test
    fun anIdleRefreshAfterAnOutsideChangeReloadsTheActivityList() =
        postedOffline { session, repository ->
            val post = repository.readScheduleActionQueue().first { it.action == "post" }
            assertTrue(repository.cancelQueuedScheduleAction(post.operationId))
            session.schedules.refreshScheduleActionQueue()
            assertEquals(
                repository
                    .findTransactionPage(BUDGET)
                    .map { it.recordId }
                    .toSet(),
                session.activity.activityTransactionRecords
                    .map { it.recordId }
                    .toSet(),
            )
        }

    private fun postedOffline(check: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, RECORDS, "https://old.example.test")
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.activity.ensureActivityTransactionsLoaded(BUDGET)
                assertEquals(listOf("t0"), session.activity.activityTransactionRecords.map { it.recordId })
                assertTrue(session.postScheduleWithUndo(BUDGET, rent, 0, null))
                assertTrue(session.postScheduleWithUndo(BUDGET, gym, 0, null))
                assertTrue(session.postScheduleWithUndo(BUDGET, savings, 0, null))
                check(session, repository)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    private fun activityItems(session: TandemMobileSession): List<TransactionItem> =
        buildLiveTransactionItems(
            session.activity.activityTransactionRecords.toList(),
            session.accountRecords,
            session.payeeRecords,
            session.categoryRecords,
            null,
            null,
            "2026-11-20",
            ENGLISH_TRANSACTION_DATE_LABELS,
            testMissingNames(),
        )

    private suspend fun searchRows(
        repository: LocalBudgetRepository,
        session: TandemMobileSession,
    ) = buildSearchActivityRecords(
        repository.observeSearchableTransactions(BUDGET).first(),
        session.accountRecords.associate { it.recordId to checkNotNull(it.recordName()) },
        session.payeeRecords.associate { it.recordId to checkNotNull(it.recordName()) },
        emptyMap(),
        emptyMap(),
        testMissingNames(),
        SearchCounting(emptySet(), emptyMap()),
    )

    private fun bill(
        id: String,
        name: String,
        nextDate: String,
        amount: Long,
    ) = LiveScheduleSummary(id, name, nextDate, "\"$nextDate\"", "checking", "Checking", null, amount, null, "is", true)

    private companion object {
        const val BUDGET = "budget-1"
        const val SCHEDULE =
            """{"id":"s1","name":"Rent","rule":null,"next_date":"2026-11-25","completed":false,"posts_transaction":false,""" +
                """"payee":"landlord","account":"checking","amount":-90000,"amountOp":"is","date":"2026-11-25"}"""
        val RECORDS =
            listOf(
                cachedRecord("account", "checking", "r", """{"id":"checking","name":"Checking","balance_current":-1000}"""),
                cachedRecord("account", "savings", "r", """{"id":"savings","name":"Savings"}"""),
                cachedRecord("category", "rent", "r", """{"id":"rent","name":"Rent","group_id":"g1"}"""),
                cachedRecord("category", "food", "r", """{"id":"food","name":"Food","group_id":"g1"}"""),
                cachedRecord("payee", "landlord", "r", """{"id":"landlord","name":"Landlord"}"""),
                cachedRecord("payee", "gym", "r", """{"id":"gym","name":"Gym"}"""),
                cachedRecord("payee", "xfer", "r", """{"id":"xfer","name":"Transfer","transfer_acct":"savings"}"""),
                cachedRecord("schedule", "s1", "r", SCHEDULE),
                cachedRecord(
                    "schedule",
                    "s2",
                    "r",
                    SCHEDULE.replace(""""id":"s1"""", """"id":"s2"""").replace("landlord", "gym").replace("2026-11-25", "2999-12-31"),
                ),
                cachedRecord(
                    "schedule",
                    "s5",
                    "r",
                    SCHEDULE.replace(""""id":"s1"""", """"id":"s5"""").replace("landlord", "xfer").replace("2026-11-25", "2026-11-26"),
                ),
                cachedRecord(
                    "rule",
                    "r1",
                    "r",
                    """{"id":"r1","stage":null,"conditionsOp":"and",""" +
                        """"conditions":[{"op":"is","field":"payee","value":"gym","type":"id"}],""" +
                        """"actions":[{"op":"set","field":"category","value":"rent","options":{"splitIndex":1}},""" +
                        """{"op":"set","field":"category","value":"food","options":{"splitIndex":2}},""" +
                        """{"op":"set-split-amount","value":-30000,"options":{"splitIndex":1,"method":"fixed-amount"}},""" +
                        """{"op":"set-split-amount","options":{"splitIndex":2,"method":"remainder"}}]}""",
                ),
                cachedRecord(
                    "transaction",
                    "t0",
                    "r",
                    """{"id":"t0","date":"2026-11-01","account":"checking","amount":-1000}""",
                ).copy(recordDate = "2026-11-01", accountId = "checking", amountMinor = -1_000L),
            )
    }
}
