package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.budget.markTransactionsReconciled
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = "budget-1"
private const val OTHER_BUDGET = "budget-2"

/** A transaction write asked for before the storage was swapped is not made in the storage opened since. */
@RunWith(RobolectricTestRunner::class)
class StorageSwapGuardTest {
    @get:Rule
    val databases = TestDatabases()

    private val database = databases.open()
    private val other = databases.open()
    private val server = SplitDeleteFlowTest.PlainActualServer().apply { down = true }
    private val session =
        databases.track(
            TandemMobileSession(
                TandemApiClient(http = server.http),
                database,
                { 1_000L },
                memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                currentDateIso = { "2026-12-30" },
            ),
        )

    @Test
    fun aNewTransactionIsRefused() {
        val write: suspend () -> Boolean = {
            session.transactions.createTransaction(BUDGET, "checking", null, null, "12.00", "2026-12-30", "Bakery", null)
        }

        assertRefusedAfterASwap(write)

        assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)
    }

    @Test
    fun anEditedTransactionIsRefused() {
        val write: suspend () -> Boolean = {
            session.transactions.updateTransaction(BUDGET, "txn-1", "12.00", "Bakery", -1_000L, "Spending")
        }

        assertRefusedAfterASwap(write)

        assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)
    }

    @Test
    fun aReconciliationIsRefused() {
        assertRefusedAfterASwap { session.budgetEdits.markTransactionsReconciled(BUDGET, "checking", setOf("txn-1"), emptyMap()) }
    }

    @Test
    fun aBulkEditIsRefused() {
        assertRefusedAfterASwap {
            session.transactions.applyBulkEdit(BUDGET, listOf("txn-1"), BulkTransactionEdit.AddTag("holiday"))
        }
    }

    /** The same [write] is then made without a swap in between, which shows that only the swap kept it out. */
    private fun assertRefusedAfterASwap(write: suspend () -> Boolean) =
        runBlocking {
            session.restoreStoredSession()
            seed(database)
            seed(other)
            session.loadLocalRecords(BUDGET)

            val refused =
                session.finishing(BUDGET) { _ ->
                    session.bindEncryptedBudgetDatabase(OTHER_BUDGET, other)
                    session.loadLocalRecords(BUDGET)
                    write()
                }

            assertFalse(refused)
            assertEquals(emptyList(), pending(database))
            assertEquals(emptyList(), pending(other))
            val refusal = session.transactionWriteMessage
            assertTrue(write())
            assertTrue(pending(other).isNotEmpty())
            session.reportTransactionWriteMessage(refusal)
        }

    private suspend fun pending(storage: TandemDatabase) = LocalBudgetRepository(storage) { 1_000L }.readPendingWrites(BUDGET)

    private suspend fun seed(storage: TandemDatabase) {
        LocalBudgetRepository(storage) { 1_000L }
            .applyFullSnapshot(
                budgetId = BUDGET,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Checking"}"""),
                        cachedRecord(
                            "transaction",
                            "txn-1",
                            "r2",
                            """{"id":"txn-1","amount":-1000,"account":"checking","date":"2026-12-28","cleared":true}""",
                        ).copy(accountId = "checking", amountMinor = -1_000L, recordDate = "2026-12-28"),
                    ),
            )
    }
}
