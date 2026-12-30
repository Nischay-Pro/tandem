package app.tandemforactual.ui

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.applyBulkEdits
import app.tandemforactual.ui.core.session.transactions.deleteSelectionWithUndo
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.duplicateTransactions
import app.tandemforactual.ui.core.session.transactions.mergeTransactions
import app.tandemforactual.ui.core.session.transactions.undoSentDeletes
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.session.whileOpen
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.core.state.findSplit
import app.tandemforactual.ui.core.state.transactionWithParent
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_applied
import app.tandemforactual.ui.generated.resources.session_api_device_offline
import app.tandemforactual.ui.generated.resources.session_bulk_marked_cleared
import app.tandemforactual.ui.generated.resources.session_bulk_merge_amounts_differ
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_message_unchanged
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_delete_review_first
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Bulk actions from the activity selection: what they queue, how they group, and how one undo takes them back. */
@RunWith(RobolectricTestRunner::class)
class BulkTransactionEditsTest {
    private class Budget(
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
        val database: TandemDatabase,
    ) {
        suspend fun queued(): List<OutboxOperationEntity> = repository.readPendingWrites(BUDGET).filter { it.status == "queued" }

        suspend fun undo() = checkNotNull(session.transactions.undoNotice?.undo).invoke()
    }

    private suspend fun Budget.putWaitingBill() {
        val body = """{"id":"b1","date":"2026-11-02","account":"checking","amount":-700,"postedBillOperation":"op-1"}"""
        database.budgetRecordDao().put(
            BudgetRecordEntity(
                BUDGET,
                "transaction",
                "b1",
                null,
                null,
                body,
                false,
                false,
                "generation-1",
                "2026-11-02",
                "checking",
                null,
                null,
                -700L,
                "2026-11",
            ),
        )
    }

    private fun withBudget(block: suspend Budget.() -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                session.whileOpen { Budget(repository, session, database).block() }
            } finally {
                database.close()
            }
        }

    private fun records() =
        listOf(
            record("t1", """"amount":-1000,"notes":"lunch","cleared":false"""),
            record("t2", """"amount":-1000,"notes":null,"cleared":false,"importedId":"bank-1""""),
            record("t3", """"amount":-500,"notes":null,"cleared":true,"reconciled":true"""),
            record(
                "p1",
                """"amount":-900,"cleared":false,"isParent":true,"category":null,""" +
                    """"subtransactions":[{"id":"c1","amount":-400,"category":"food"},{"id":"c2","amount":-500,"category":"rent"}]""",
            ),
            record("c1", """"amount":-400,"cleared":false,"isChild":true,"parentId":"p1","category":"food""""),
            record("c2", """"amount":-500,"cleared":false,"isChild":true,"parentId":"p1","category":"rent""""),
        )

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

    private fun OutboxOperationEntity.patch(): JsonObject = Json.parseToJsonElement(patchJson).jsonObject

    @Test
    fun aSplitLineIsClearedThroughItsSplitAndOneUndoTakesTheWholeActionBack() =
        withBudget {
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf("c1", "c2", "t1", "t3"), BulkTransactionEdit.SetCleared(true)))
            val writes = queued()
            assertEquals(setOf("p1", "t1"), writes.map { it.recordId }.toSet())
            assertEquals(1, writes.mapNotNull { bulkGroupOf(it.idempotencyKey) }.distinct().size)
            assertEquals(
                "true",
                writes
                    .first()
                    .patch()["cleared"]
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(
                uiText(
                    Res.string.session_bulk_message_unchanged,
                    uiText(Res.string.session_bulk_marked_cleared),
                    pluralUiText(Res.plurals.session_bulk_transaction_count, 2, "2"),
                    "1",
                ),
                session.transactions.undoNotice?.message,
            )

            undo()
            assertTrue(queued().isEmpty())
        }

    @Test
    fun aRuleWithTwoActionsIsOneActionAndOneUndoTakesBothBack() =
        withBudget {
            val edits = listOf(BulkTransactionEdit.SetCategory("food"), BulkTransactionEdit.SetCleared(true))
            assertTrue(session.transactions.applyBulkEdits(BUDGET, listOf("t1", "t2"), edits, uiText(Res.string.rules_applied)))
            val writes = queued()
            assertEquals(setOf("t1", "t2"), writes.map { it.recordId }.toSet())
            assertEquals(1, writes.mapNotNull { bulkGroupOf(it.idempotencyKey) }.distinct().size)
            writes.forEach {
                assertEquals("food", it.patch()["category"]?.jsonPrimitive?.content)
                assertEquals("true", it.patch()["cleared"]?.jsonPrimitive?.content)
            }
            assertEquals(
                uiText(
                    Res.string.session_dot_pair,
                    uiText(Res.string.rules_applied),
                    pluralUiText(Res.plurals.session_bulk_transaction_count, 2, "2"),
                ),
                session.transactions.undoNotice?.message,
            )

            undo()
            assertTrue(queued().isEmpty())
        }

    @Test
    fun aBulkEditJoinsAnEditStillWaitingAndUndoPutsThatEditBack() =
        withBudget {
            assertTrue(session.transactions.updateTransaction(BUDGET, "t1", "10.00", "first", -1000L, "Spending"))
            val earlier = queued().single()
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf("t1"), BulkTransactionEdit.AddTag("work")))
            val joined = queued().single()
            assertNotEquals(earlier.operationId, joined.operationId)
            assertEquals("superseded", repository.findWrite(earlier.operationId)?.status)
            assertEquals("first #work", joined.patch()["notes"]?.jsonPrimitive?.content)

            undo()
            assertEquals(
                "first",
                queued()
                    .single()
                    .patch()["notes"]
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun nothingIsQueuedWhenEveryTransactionAlreadyMatches() =
        withBudget {
            assertFalse(session.transactions.applyBulkEdit(BUDGET, listOf("t3"), BulkTransactionEdit.SetCleared(false)))
            assertNotNull(session.transactionWriteMessage)
            assertTrue(queued().isEmpty())
        }

    @Test
    fun duplicatingASplitLineCopiesTheWholeSplit() =
        withBudget {
            assertTrue(session.transactions.duplicateTransactions(BUDGET, listOf("c1", "c2", "t1")))
            val creates = queued()
            assertEquals(2, creates.size)
            assertTrue(creates.all { it.action == "CREATE" && !it.recordId.startsWith("tandem:") })
            val split = creates.first { "subtransactions" in it.patch() }
            assertEquals(2, (split.patch()["subtransactions"] as JsonArray).size)

            undo()
            assertTrue(queued().isEmpty())
        }

    @Test
    fun mergingKeepsTheImportedTransactionAndDeletesTheOther() =
        withBudget {
            assertTrue(session.transactions.mergeTransactions(BUDGET, listOf("t1", "t2")))
            val writes = queued().associateBy { it.recordId }
            assertEquals("UPDATE", writes.getValue("t2").action)
            assertEquals(
                "lunch",
                writes
                    .getValue("t2")
                    .patch()["notes"]
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals("DELETE", writes.getValue("t1").action)
            assertEquals(bulkGroupOf(writes.getValue("t1").idempotencyKey), bulkGroupOf(writes.getValue("t2").idempotencyKey))

            assertFalse(session.transactions.mergeTransactions(BUDGET, listOf("t2", "t3")))
            assertEquals(uiText(Res.string.session_bulk_merge_amounts_differ), session.transactionWriteMessage)
        }

    @Test
    fun deletingSeveralSendsThemAsOneChange() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("t1", "t2")))
            val groups = queued().map { bulkGroupOf(it.idempotencyKey) }
            assertEquals(2, groups.size)
            assertNotNull(groups.first())
            assertEquals(1, groups.distinct().size)
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("t3")))
            assertNull(bulkGroupOf(queued().single { it.recordId == "t3" }.idempotencyKey))
        }

    @Test
    fun deletingSeveralLeavesOutABillWaitingToSyncWhereverItIsInTheSelectionAndSaysHowMany() =
        withBudget {
            putWaitingBill()
            for (order in listOf(listOf("b1", "t1", "t2"), listOf("t1", "b1", "t2"), listOf("t1", "t2", "b1"))) {
                val outcome = session.transactions.deleteSelectionWithUndo(BUDGET, order.toSet())
                assertFalse(outcome.done)
                assertEquals(setOf("b1"), outcome.remaining)
                assertEquals(setOf("t1", "t2"), queued().map { it.recordId }.toSet())
                assertEquals(
                    uiText(
                        Res.string.session_bulk_message_left_out,
                        pluralUiText(Res.plurals.session_transactions_deleted, 2, formatInteger(2)),
                        pluralUiText(Res.plurals.session_bulk_transaction_count, 1, formatInteger(1)),
                    ),
                    session.transactions.undoNotice?.message,
                )
                session.transactions.undoTransactionDeletes(assertNotNull(session.transactions.undoNotice))
                assertEquals(emptyList(), queued())
            }
        }

    @Test
    fun deletingAWholeSplitAndLeavingOutABillKeepsOnlyTheBillSelected() =
        withBudget {
            putWaitingBill()
            val outcome = session.transactions.deleteSelectionWithUndo(BUDGET, linkedSetOf("c1", "b1", "c2"))

            assertFalse(outcome.done)
            assertEquals(setOf("b1"), outcome.remaining)
            assertEquals(setOf("p1"), queued().map { it.recordId }.toSet())
        }

    @Test
    fun deletingEveryPartOfASplitTogetherDeletesTheSplitAndOnePartLeavesTheRest() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1", "t1", "c2")))
            assertEquals(setOf("t1", "p1"), queued().map { it.recordId }.toSet())
            val notice = assertNotNull(session.transactions.undoNotice)
            assertEquals(pluralUiText(Res.plurals.session_transactions_deleted, 3, "3"), notice.message)
            session.transactions.undoTransactionDeletes(notice)
            assertTrue(queued().isEmpty())

            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))
            assertEquals(listOf("c1"), queued().map { it.recordId })
        }

    @Test
    fun undoingASentDeleteWithoutANetworkSaysSoAtOnce() =
        withBudget {
            DeviceConnectivity.report(false)
            try {
                assertEquals(setOf("c1"), session.transactions.undoSentDeletes(repository, BUDGET, setOf("c1")))
                assertEquals(uiText(Res.string.session_api_device_offline), session.transactions.undoNotice?.message)
            } finally {
                DeviceConnectivity.report(null)
            }
        }

    @Test
    fun aSplitWithAPartWaitingToBeDeletedShowsTheOthersAndTakesNoEditUntilItSyncs() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))

            val split = assertNotNull(findSplit(repository.transactionWithParent(BUDGET, "p1"), "p1", { it }, { it.toString() }))
            assertEquals(listOf<String?>("c2"), split.lines.map { it.id })

            val edit = SplitEdit("p1", listOf(SplitEditLine("c2", -900, "rent")), -900, "", null)
            assertFalse(session.transactions.updateSplit(BUDGET, edit))
            assertEquals(pendingTransactionEditMessage(), session.transactionWriteMessage)
            assertEquals(listOf("c1"), queued().map { it.recordId })
        }

    @Test
    fun aSplitWithAPartWaitingToBeDeletedKeepsThatPartHiddenFromOtherEdits() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))

            assertFalse(session.transactions.applyBulkEdit(BUDGET, listOf("c2"), BulkTransactionEdit.SetCleared(true)))
            assertFalse(session.transactions.duplicateTransactions(BUDGET, listOf("c2")))

            assertEquals(listOf("c1"), queued().map { it.recordId })
            assertEquals(true, repository.findRecord(BUDGET, "transaction", "c1")?.localDeleted)
        }

    @Test
    fun aRecategorizedPartHoldsBackOnlyWhatWouldSendOrCopyItsOldCategory() =
        withBudget {
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf("c1"), BulkTransactionEdit.SetCategory("rent")))
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf("c2"), BulkTransactionEdit.SetCleared(true)))
            assertEquals(setOf("c1", "p1"), queued().map { it.recordId }.toSet())
            undo()
            assertEquals(listOf("c1"), queued().map { it.recordId })

            assertFalse(session.transactions.duplicateTransactions(BUDGET, listOf("c2")))
            val lines = listOf(SplitEditLine("c1", -500, "food"), SplitEditLine("c2", -400, "rent"))
            assertFalse(session.transactions.updateSplit(BUDGET, SplitEdit("p1", lines, -900, "", null)))
            assertFalse(
                session.transactions.updateTransaction(
                    budgetId = BUDGET,
                    transactionId = "p1",
                    amountText = "9.00",
                    notes = "",
                    originalAmountMinor = -900L,
                    transactionType = SPENDING,
                    removeSplit = true,
                ),
            )
            assertEquals(pendingTransactionEditMessage(), session.transactionWriteMessage)
            assertEquals(listOf("c1"), queued().map { it.recordId })
        }

    @Test
    fun theTransactionLeftOnceEveryPartIsDeletedTakesNoEditUntilTheySync() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c2")))
            assertEquals(false, repository.findRecord(BUDGET, "transaction", "p1")?.isParent)

            assertFalse(session.transactions.applyBulkEdit(BUDGET, listOf("p1"), BulkTransactionEdit.AddTag("work")))
            assertFalse(
                session.transactions.updateTransaction(
                    budgetId = BUDGET,
                    transactionId = "p1",
                    amountText = "9.00",
                    notes = "categorized",
                    originalAmountMinor = -900L,
                    transactionType = SPENDING,
                ),
            )
            assertEquals(pendingTransactionEditMessage(), session.transactionWriteMessage)

            assertEquals(setOf("c1", "c2"), queued().map { it.recordId }.toSet())
            assertEquals(true, repository.findRecord(BUDGET, "transaction", "c1")?.localDeleted)
        }

    @Test
    fun aSplitPickedWithAPartOrAfterOneIsDeletedAsOne() =
        withBudget {
            for (picked in listOf(linkedSetOf("c1", "p1"), linkedSetOf("p1", "c1"))) {
                assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, picked))
                assertEquals(listOf("p1"), queued().map { it.recordId })
                session.transactions.undoTransactionDeletes(assertNotNull(session.transactions.undoNotice))
                assertTrue(queued().isEmpty())
            }

            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c2", "t1")))
            assertEquals(setOf("p1", "t1"), queued().map { it.recordId }.toSet())
        }

    @Test
    fun aSplitWaitsForAPartsDeleteThatIsAlreadyOnItsWay() =
        withBudget {
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("c1")))
            assertNotNull(repository.claimNextWrite(BUDGET))

            assertFalse(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf("p1")))
            assertEquals(uiText(Res.string.session_delete_review_first), session.transactionWriteMessage)
            assertTrue(queued().isEmpty())
        }

    @Test
    fun movingAWaitingReconciledTransactionUnreconcilesItAndOthersStaySendable() =
        withBudget {
            val body =
                """{"account":"checking","amount":-250,"date":"2026-11-12","payee":null,"category":null,"notes":"n","cleared":true"""
            repository.enqueueWrite(create("tandem:locked", "$body,\"reconciled\":true}"))
            repository.enqueueWrite(create("tandem:plain", "$body}"))

            val ids = listOf("tandem:locked", "tandem:plain")
            assertTrue(session.transactions.applyBulkEdit(BUDGET, ids, BulkTransactionEdit.MoveToAccount("savings")))

            val patches = queued().associate { it.recordId to it.patch() }
            assertEquals("false", patches.getValue("tandem:locked")["reconciled"]?.jsonPrimitive?.content)
            assertNull(patches.getValue("tandem:plain")["reconciled"])
            assertEquals(setOf("savings"), patches.values.map { it["account"]?.jsonPrimitive?.content }.toSet())
        }

    private fun create(
        id: String,
        json: String,
    ) = LocalWriteRequest(
        operationId = "create-$id",
        idempotencyKey = "create-$id",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = json,
        optimisticJson = json,
        createdAtEpochMs = 100L,
        optimisticProjection =
            LocalRecordProjection(
                recordDate = "2026-11-12",
                accountId = "checking",
                categoryId = null,
                payeeId = null,
                amountMinor = -250L,
                budgetMonth = "2026-11",
            ),
    )
}
