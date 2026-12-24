package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_reconcile_balance_changed
import app.tandemforactual.ui.generated.resources.session_reconcile_nothing
import app.tandemforactual.ui.generated.resources.session_reconcile_sync_pending_first
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountReconcileWriteTest {
    @Test
    fun reconcileLocksClearedTransactionsAndOnlyUnclearsWhatTheUserUnticked() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) =
                    openBudget(
                        database,
                        transaction("already-cleared", cleared = true),
                        transaction("unticked", cleared = true),
                        transaction("newly-ticked", cleared = false),
                        transaction("untouched", cleared = false),
                    )

                assertTrue(
                    session.budgetEdits.markTransactionsReconciled(
                        "budget-1",
                        "checking",
                        setOf("already-cleared", "unticked", "newly-ticked", "untouched"),
                        mapOf("newly-ticked" to true, "unticked" to false),
                    ),
                    session.transactionWriteMessage?.toString(),
                )

                val patches =
                    repository.readPendingWrites("budget-1").associate { write ->
                        write.recordId to Json.parseToJsonElement(write.patchJson).jsonObject.booleans()
                    }
                assertEquals(
                    mapOf(
                        "already-cleared" to mapOf("reconciled" to true),
                        "unticked" to mapOf("cleared" to false),
                        "newly-ticked" to mapOf("cleared" to true, "reconciled" to true),
                    ),
                    patches,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun aConfirmedDifferenceIsAddedAsActualsReconciliationTransactionAndLockedWithTheRest() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) = openBudget(database, transaction("ticked", cleared = true))

                assertTrue(
                    session.budgetEdits.markTransactionsReconciled(
                        "budget-1",
                        "checking",
                        setOf("ticked"),
                        emptyMap(),
                        ReconcileAdjustment(-250L, "Reconciliation balance adjustment", -1_000L),
                    ),
                    session.transactionWriteMessage?.toString(),
                )

                val writes = repository.readPendingWrites("budget-1")
                assertEquals(listOf("CREATE", "UPDATE"), writes.map { it.action }.sorted())
                val created = writes.single { it.action == "CREATE" }
                assertEquals(created.recordId, UUID.fromString(created.recordId).toString())
                val expected =
                    """{"account":"checking","amount":-250,"date":"2026-11-12","payee":null,"category":null,""" +
                        """"notes":"Reconciliation balance adjustment","cleared":true,"reconciled":true,"rules_set_category":true}"""
                assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(created.patchJson))
                val shown = repository.findRecord("budget-1", "transaction", created.recordId)
                assertEquals(-250L, shown?.amountMinor)
                assertEquals("2026-11-12", shown?.recordDate)
                assertEquals(true, shown?.cleared)
                assertEquals(true, shown?.reconciled)
            } finally {
                database.close()
            }
        }

    @Test
    fun aDifferenceCanBeAddedOnceWhenEverythingIsReconciled() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) = openBudget(database)

                assertFalse(session.budgetEdits.markTransactionsReconciled("budget-1", "checking", emptySet(), emptyMap()))
                assertEquals(uiText(Res.string.session_reconcile_nothing), session.transactionWriteMessage)
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())

                val adjustment = ReconcileAdjustment(1_234L, "Reconciliation balance adjustment", 0L)
                assertTrue(session.budgetEdits.markTransactionsReconciled("budget-1", "checking", emptySet(), emptyMap(), adjustment))
                assertEquals(1_234L, repository.readPendingWrites("budget-1").single().optimisticAmountMinor)

                assertFalse(session.budgetEdits.markTransactionsReconciled("budget-1", "checking", emptySet(), emptyMap(), adjustment))
                assertEquals(uiText(Res.string.session_reconcile_balance_changed), session.transactionWriteMessage)
                assertEquals(1, repository.readPendingWrites("budget-1").size)
            } finally {
                database.close()
            }
        }

    @Test
    fun noDifferenceIsAddedWhenATickedTransactionCannotBeReconciled() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) = openBudget(database, transaction("ticked", cleared = true))

                val adjustment = ReconcileAdjustment(-250L, "Reconciliation balance adjustment", -1_000L)
                val ids = setOf("ticked", "missing")
                assertFalse(session.budgetEdits.markTransactionsReconciled("budget-1", "checking", ids, emptyMap(), adjustment))
                assertEquals(uiText(Res.string.session_reconcile_sync_pending_first), session.transactionWriteMessage)
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun theQuestionIsRefusedBeforeItOpensWhenATickedTransactionCannotBeReconciled() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) = openBudget(database, transaction("ticked", cleared = true))

                assertFalse(session.budgetEdits.canReconcileTicked("budget-1", "checking", setOf("ticked", "missing"), emptyMap()))
                assertEquals(uiText(Res.string.session_reconcile_sync_pending_first), session.transactionWriteMessage)
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun theQuestionOpensAsBeforeWhenEverythingTickedCanBeReconciledAndNothingIsPosted() =
        runBlocking {
            val database = newDatabase()
            try {
                val (session, repository) = openBudget(database, transaction("ticked", cleared = true))

                assertTrue(session.budgetEdits.canReconcileTicked("budget-1", "checking", setOf("ticked"), emptyMap()))
                assertEquals(null, session.transactionWriteMessage)
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())
            } finally {
                database.close()
            }
        }

    private suspend fun openBudget(
        database: TandemDatabase,
        vararg records: RemoteBudgetRecord,
    ): Pair<TandemMobileSession, LocalBudgetRepository> {
        val session =
            TandemMobileSession(
                TandemApiClient(),
                database,
                { 1_000L },
                credentialStore = storedSession(),
                currentDateIso = { "2026-11-12" },
            )
        session.restoreStoredSession()
        assertTrue(session.isAuthenticated)
        val repository = LocalBudgetRepository(database) { 1_000L }
        repository.applyFullSnapshot(
            budgetId = "budget-1",
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records = records.toList(),
        )
        return session to repository
    }

    private fun JsonObject.booleans() = mapValues { it.value.jsonPrimitive.boolean }

    private fun transaction(
        id: String,
        cleared: Boolean,
    ) = RemoteBudgetRecord(
        budgetId = "budget-1",
        recordType = "transaction",
        recordId = id,
        revision = "revision-$id",
        bodyJson = """{"id":"$id","amount":-1000,"account":"checking","date":"2026-11-01","cleared":$cleared,"reconciled":false}""",
        generation = "generation-1",
        accountId = "checking",
        amountMinor = -1_000L,
    )

    private fun storedSession() =
        object : DeviceCredentialStore {
            override fun read(): String =
                """{"serverUrl":"https://budget.example.test","token":"saved-token","deviceId":"device-1","principalId":"person-1","budgetIds":["budget-1"]}"""

            override fun write(value: String) = Unit

            override fun clear() = Unit
        }
}
