package app.tandemforactual.ui.core.session.budget

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.markWriteRejected
import app.tandemforactual.data.store.observeClearedAccountBalance
import app.tandemforactual.data.store.observeRecentTransactionsForAccount
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.feature.accounts.reconcilableTransactions
import app.tandemforactual.ui.feature.accounts.reconcileTickedIds
import app.tandemforactual.ui.feature.accounts.reconciliationClearedBalanceMinor
import app.tandemforactual.ui.feature.accounts.reconciliationDifferenceMinor
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reconciling an account that holds a split with a transfer part, sent to a real Actual budget. */
@RunWith(RobolectricTestRunner::class)
class ReconcileSplitsTest {
    private class ActualBudget(
        path: String,
    ) {
        val db = ActualDatabase(AndroidSQLiteDriver().open(path))
        private val store = ActualMessageStore(db)
        private val writer = ActualWriter(store, store.loadClock().also(store::resetNode), { NOW }) { UUID.randomUUID().toString() }
        private val edits = ActualBudgetEdits(writer, { TODAY })
        private val reader = ActualBudgetReader(db)
        val checking = edits.createAccount("Checking", false, null)
        val savings = edits.createAccount("Savings", false, null)
        private val toSavings = id("SELECT id FROM payees WHERE transfer_acct = ?", savings)
        val split = add(-3_000L, listOf(mapOf("amount" to -1_900L), mapOf("amount" to -1_100L, "payee" to toSavings)))
        val plain = add(-500L, null)
        val otherSide = id("SELECT id FROM v_transactions WHERE account = ?", savings)

        fun id(
            sql: String,
            arg: String,
        ) = checkNotNull(db.first(sql, arg))["id"] as String

        private fun add(
            amount: Long,
            parts: List<Map<String, Any?>>?,
        ): String {
            val transaction = mapOf("date" to TODAY, "amount" to amount, "cleared" to true)
            val lines: Map<String, Any?> = if (parts == null) emptyMap() else mapOf("subtransactions" to parts)
            return ActualTransactions(writer).addTransactions(checking, listOf(transaction + lines), runTransfers = true).first()
        }

        fun transaction(id: String): JsonObject = checkNotNull(reader.transaction(id))

        fun parts(): List<String> =
            db.query("SELECT id FROM v_transactions WHERE parent_id = ? ORDER BY sort_order DESC", split).map { it["id"] as String }

        fun apply(write: OutboxOperationEntity): OperationStatus {
            val patch = Json.parseToJsonElement(write.patchJson).jsonObject
            val base = Json.parseToJsonElement(checkNotNull(write.baseSnapshotJson)).jsonObject
            return ActualTransactionOperations(writer)
                .submit(write.operationId, write.recordId, write.action.lowercase(), patch, base)
                .status
        }

        fun deleteTransferPart() {
            val part = parts().last()
            val deleted = ActualTransactionOperations(writer).submit("gone", part, "delete", JsonObject(emptyMap()), transaction(part))
            assertEquals(OperationStatus.COMMITTED, deleted.status)
        }

        fun records(): List<RemoteBudgetRecord> =
            reader.read(TODAY).records.filter { it.type == "transaction" }.map { record ->
                RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = record.type,
                    recordId = record.id,
                    revision = record.revision,
                    bodyJson = record.body.toString(),
                    generation = "generation-1",
                    recordDate = TODAY,
                    accountId = record.body.text("account"),
                    categoryId = record.body.text("category"),
                    payeeId = record.body.text("payee"),
                    amountMinor = (record.body["amount"] as? JsonPrimitive)?.longOrNull,
                )
            }

        private fun JsonObject.text(field: String): String? = (this[field] as? JsonPrimitive)?.contentOrNull
    }

    private class Phone(
        val actual: ActualBudget,
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
    ) {
        suspend fun rows(): List<TransactionItem> {
            val records = repository.observeRecentTransactionsForAccount(BUDGET, actual.checking, 100, 0).first()
            val items =
                buildLiveTransactionItems(
                    records,
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    null,
                    null,
                    TODAY,
                    ENGLISH_TRANSACTION_DATE_LABELS,
                    MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category"),
                )
            return reconcilableTransactions(records, items)
        }

        suspend fun clearedBalance(ticks: Map<String, Boolean> = emptyMap()): Long {
            val rows = rows()
            val saved = repository.observeClearedAccountBalance(BUDGET, actual.checking).first()
            return reconciliationClearedBalanceMinor(saved, rows, reconcileTickedIds(rows, ticks))
        }

        suspend fun reconcile(
            ids: Set<String>,
            choices: Map<String, Boolean> = emptyMap(),
        ) = assertTrue(
            session.budgetEdits.markTransactionsReconciled(BUDGET, actual.checking, ids, choices),
            session.transactionWriteMessage?.toString(),
        )

        suspend fun queued() = repository.readPendingWrites(BUDGET).filter { it.status == "queued" }

        suspend fun send() {
            repeat(queued().size) { assertEquals(OperationStatus.COMMITTED, actual.apply(checkNotNull(repository.claimNextWrite(BUDGET)))) }
        }
    }

    private fun withPhone(
        before: ActualBudget.() -> Unit = {},
        block: suspend Phone.() -> Unit,
    ) = runBlocking {
        val file = File.createTempFile("reconcile-splits", ".sqlite")
        file.writeBytes(File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes())
        val actual = ActualBudget(file.path).apply(before)
        val database = newDatabase()
        try {
            val session =
                TandemMobileSession(
                    TandemApiClient(),
                    database,
                    { 1_000L },
                    credentialStore = memoryCredentialStore(storedSession("https://budget.example.test", "person-1")),
                    currentDateIso = { TODAY },
                )
            session.restoreStoredSession()
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, actual.records())
            Phone(actual, repository, session).block()
        } finally {
            database.close()
            actual.db.close()
            file.delete()
        }
    }

    @Test
    fun aClearedSplitIsReconciledOnceWithItsPartsAndNotTheOtherSideOfItsTransfer() =
        withPhone {
            reconcile(rows().mapNotNull { it.recordId }.toSet())

            assertEquals(setOf(actual.split, actual.plain), queued().map { it.recordId }.toSet())
            assertTrue(queued().all { it.patchJson == """{"reconciled":true}""" })
            send()

            for (id in actual.parts() + actual.split + actual.plain) {
                assertEquals(JsonPrimitive(true), actual.transaction(id)["cleared"])
                assertEquals(JsonPrimitive(true), actual.transaction(id)["reconciled"])
            }
            assertEquals(JsonPrimitive(false), actual.transaction(actual.otherSide)["cleared"])
            assertEquals(JsonPrimitive(false), actual.transaction(actual.otherSide)["reconciled"])
            assertEquals(JsonPrimitive(1_100), actual.transaction(actual.otherSide)["amount"])
        }

    @Test
    fun aSplitIsListedAndCountedOnce() =
        withPhone {
            val split = rows().single { it.recordId == actual.split }
            assertEquals(setOf(actual.split, actual.plain), rows().map { it.recordId }.toSet())
            assertEquals("Split", split.category)
            assertEquals(-3_000L, split.amountMinorUnits)
            assertEquals(-3_500L, clearedBalance())
            assertEquals(-500L, clearedBalance(mapOf(actual.split to false)))

            reconcile(setOf(actual.split), mapOf(actual.split to false))

            assertEquals(-500L, clearedBalance())
            assertEquals(-3_500L, clearedBalance(mapOf(actual.split to true)))
            send()
            for (id in actual.parts() + actual.split) assertEquals(JsonPrimitive(false), actual.transaction(id)["cleared"])
        }

    @Test
    fun aSplitWithAnAmountLeftToAssignMatchesItsStatementByItsOwnTotal() =
        withPhone(before = { deleteTransferPart() }) {
            assertEquals(1, actual.parts().size)
            assertEquals(0L, reconciliationDifferenceMinor(-3_500L, clearedBalance()))
            assertEquals(0L, reconciliationDifferenceMinor(-500L, clearedBalance(mapOf(actual.split to false))))

            reconcile(setOf(actual.split), mapOf(actual.split to false))

            assertEquals(-500L, clearedBalance())
            assertEquals(-3_500L, clearedBalance(mapOf(actual.split to true)))
        }

    @Test
    fun partsPickedOnTheirOwnReconcileTheirSplit() =
        withPhone {
            reconcile(actual.parts().toSet())

            assertEquals(listOf(actual.split), queued().map { it.recordId })
        }

    @Test
    fun aSplitWhosePartsWereRefusedBeforeCanBeReconciledAgain() =
        withPhone {
            for (part in actual.parts()) {
                val body = actual.transaction(part)
                val locked = JsonObject(body + ("reconciled" to JsonPrimitive(true)))
                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "part-$part",
                        idempotencyKey = "part-$part",
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = part,
                        action = LocalWriteAction.UPDATE,
                        baseRevision = actual.records().single { it.recordId == part }.revision,
                        baseSnapshotJson = body.toString(),
                        patchJson = """{"reconciled":true}""",
                        optimisticJson = locked.toString(),
                        createdAtEpochMs = 1_000L,
                        optimisticProjection = LocalRecordProjection(TODAY, actual.checking, null, null, -1_000L, null),
                    ),
                )
                val write = checkNotNull(repository.claimNextWrite(BUDGET))
                assertEquals(OperationStatus.REJECTED, actual.apply(write))
                repository.markWriteRejected(write.operationId, SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE)
            }
            assertEquals(-3_500L, clearedBalance())

            reconcile(rows().mapNotNull { it.recordId }.toSet())
            send()

            assertEquals(JsonPrimitive(true), actual.transaction(actual.split)["reconciled"])
        }

    private companion object {
        const val BUDGET = "budget-1"
        const val TODAY = "2026-11-12"
        const val NOW = 1_794_470_400_000L
    }
}
