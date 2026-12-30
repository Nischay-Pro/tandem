package app.tandemforactual.ui

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.applyBulkEdits
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.duplicateTransactions
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.session.whileOpen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_applied
import app.tandemforactual.ui.generated.resources.session_bulk_category_set
import app.tandemforactual.ui.generated.resources.session_bulk_rest_unchanged
import app.tandemforactual.ui.generated.resources.session_bulk_stopped
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_dot_pair
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Bulk actions over more rows than one batch hold: the same results as one pass, one group, one undo. */
@RunWith(RobolectricTestRunner::class)
class BulkBatchesTest {
    private class Budget(
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
    ) {
        suspend fun queued(): List<OutboxOperationEntity> = repository.readPendingWrites(BUDGET).filter { it.status == "queued" }

        suspend fun undo() = checkNotNull(session.transactions.undoNotice?.undo).invoke()
    }

    private fun withBudget(
        between: suspend (TandemMobileSession) -> Unit = {},
        block: suspend Budget.() -> Unit,
    ) = runBlocking {
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        try {
            val repository = LocalBudgetRepository(database) { 100L }
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
            lateinit var session: TandemMobileSession
            session = TandemMobileSession(TandemApiClient(), database, { 100L }, betweenBulkBatches = { between(session) })
            session.whileOpen { Budget(repository, session).block() }
        } finally {
            database.close()
        }
    }

    private fun records() =
        (0 until ROWS).map { record("t$it", """"amount":-${it + 1},"notes":null,"cleared":false,"category":null""") } +
            record(
                "p1",
                """"amount":-900,"cleared":false,"isParent":true,"category":null,""" +
                    """"subtransactions":[{"id":"c1","amount":-400,"category":"food"},{"id":"c2","amount":-500,"category":"rent"}]""",
            ) +
            record("c1", """"amount":-400,"cleared":false,"isChild":true,"parentId":"p1","category":"food"""") +
            record("c2", """"amount":-500,"cleared":false,"isChild":true,"parentId":"p1","category":"rent"""")

    private fun record(
        id: String,
        fields: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-$id",
        bodyJson = """{"id":"$id","date":"2026-11-01","account":"checking",$fields}""",
        generation = "generation-1",
        recordDate = "2026-11-01",
        accountId = "checking",
        amountMinor =
            Json
                .parseToJsonElement("{$fields}")
                .jsonObject["amount"]
                ?.jsonPrimitive
                ?.content
                ?.toLong(),
        budgetMonth = "2026-11",
    )

    /** The rows in order, with the two lines of one split on either side of the first batch's border. */
    private fun selection() = (0 until BORDER - 1).map { "t$it" } + "c1" + "c2" + (BORDER - 1 until ROWS).map { "t$it" }

    @Test
    fun aCategoryOnManyRowsIsOneGroupAndOneUndo() =
        withBudget {
            assertTrue(session.transactions.applyBulkEdit(BUDGET, selection(), BulkTransactionEdit.SetCategory("food")))
            val writes = queued()
            assertEquals(ROWS + 1, writes.size)
            assertEquals(1, writes.mapNotNull { bulkGroupOf(it.idempotencyKey) }.distinct().size)
            writes.filter { it.recordId.startsWith("t") }.forEach {
                assertEquals(
                    "food",
                    Json
                        .parseToJsonElement(it.patchJson)
                        .jsonObject["category"]
                        ?.jsonPrimitive
                        ?.content,
                )
            }

            undo()
            assertTrue(queued().isEmpty())
            assertEquals(null, repository.findRecord(BUDGET, "transaction", "t7")?.localJson)
        }

    @Test
    fun aBulkCategoryChangeWritesNoRule() =
        withBudget {
            assertTrue(session.transactions.applyBulkEdit(BUDGET, selection(), BulkTransactionEdit.SetCategory("food")))
            assertTrue(queued().none { it.recordType != "transaction" })
        }

    @Test
    fun linesOfOneSplitInDifferentBatchesClearTheSplitOnce() =
        withBudget {
            assertTrue(session.transactions.applyBulkEdit(BUDGET, selection(), BulkTransactionEdit.SetCleared(true)))
            val writes = queued()
            assertEquals(ROWS + 1, writes.size)
            assertEquals(1, writes.count { it.recordId == "p1" })
        }

    @Test
    fun aSplitSelectedInTwoBatchesIsCopiedOnce() =
        withBudget {
            assertTrue(session.transactions.duplicateTransactions(BUDGET, selection()))
            val copies = queued().filter { it.action == "CREATE" }
            assertEquals(ROWS + 1, copies.size)
            assertEquals(1, copies.mapNotNull { bulkGroupOf(it.idempotencyKey) }.distinct().size)

            undo()
            assertTrue(queued().isEmpty())
        }

    @Test
    fun aRuleWithTwoActionsAcrossABatchBorderWritesEachRowOnce() =
        withBudget {
            val edits = listOf(BulkTransactionEdit.SetCategory("food"), BulkTransactionEdit.SetCleared(true))
            assertTrue(session.transactions.applyBulkEdits(BUDGET, selection(), edits, uiText(Res.string.rules_applied)))
            val writes = queued()
            assertEquals(ROWS + 2, writes.size)
            assertEquals(1, writes.count { it.recordId == "p1" })
            assertEquals(writes.size, writes.map { it.recordId }.distinct().size)
            writes.filter { it.recordId.startsWith("t") }.forEach {
                val patch = Json.parseToJsonElement(it.patchJson).jsonObject
                assertEquals("food", patch["category"]?.jsonPrimitive?.content)
                assertEquals("true", patch["cleared"]?.jsonPrimitive?.content)
            }
        }

    @Test
    fun manyDeletesKeepNoIdsInTheNoticeAndUndoByGroup() =
        withBudget {
            val ids = (0 until ROWS).map { "t$it" }.toSet()
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, ids))
            val notice = assertNotNull(session.transactions.undoNotice)
            assertTrue(notice.transactionIds.isEmpty())
            assertNotNull(notice.deleteGroup)
            assertEquals(ROWS, queued().count { it.action == "DELETE" })

            session.transactions.undoTransactionDeletes(notice)
            assertTrue(queued().isEmpty())
        }

    @Test
    fun readOnlyModeStopsTheRunAfterTheBatchInHandAndKeepsWhatWasQueued() =
        withBudget(between = { it.setReadOnlyMode(enabled = true) }) {
            val everyRow = (0 until ROWS).map { "t$it" }
            assertFalse(session.transactions.applyBulkEdit(BUDGET, everyRow, BulkTransactionEdit.SetCategory("food")))
            assertEquals(BORDER, queued().size)
            assertEquals(ReadOnlyReason.LOCKED, session.writeLock.reason())
            val said =
                uiText(
                    Res.string.session_dot_pair,
                    uiText(Res.string.session_bulk_category_set),
                    pluralUiText(Res.plurals.session_bulk_transaction_count, BORDER, formatInteger(BORDER)),
                )
            assertEquals(uiText(Res.string.session_bulk_rest_unchanged, said), session.transactions.undoNotice?.message)
        }

    @Test
    fun cancelStopsAfterTheBatchInHandAndTheNoticeSaysHowFarItGot() =
        withBudget(
            between = {
                it.transactions.undoNotices
                    .firstNotNullOf { notice -> notice.undo }
                    .invoke()
            },
        ) {
            val everyRow = (0 until ROWS).map { "t$it" }
            assertFalse(session.transactions.applyBulkEdit(BUDGET, everyRow, BulkTransactionEdit.SetCategory("food")))
            assertEquals(BORDER, queued().size)
            val stopped =
                uiText(
                    Res.string.session_bulk_stopped,
                    uiText(
                        Res.string.session_dot_pair,
                        uiText(Res.string.session_bulk_category_set),
                        pluralUiText(Res.plurals.session_bulk_transaction_count, BORDER, formatInteger(BORDER)),
                    ),
                    formatInteger(BORDER),
                    formatInteger(ROWS),
                )
            assertEquals(stopped, session.transactions.undoNotice?.message)
        }

    private companion object {
        const val ROWS = 1_300
        const val BORDER = 500
        const val BUDGET = "budget-1"
    }
}
