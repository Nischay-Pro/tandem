package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.editsFixture
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.WaitingEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Changes to a split while deletes of its parts still wait to sync. */
class SplitPartWritesTest {
    private val actual = editsFixture()
    private val operations = ActualTransactionOperations(actual.edits.writer)
    private val reader = ActualBudgetReader(actual.db)
    private val split = synced(SPLIT)
    private val parts = parseSubtransactions(split.toString()).orEmpty()
    private val records =
        listOf(storedRecord("transaction", SPLIT, split.toString())) +
            parts.map { storedRecord("transaction", checkNotNull(it.displayString("id")), it.toString()) }
    private val partIds = parts.map { checkNotNull(it.displayString("id")) }
    private val account = checkNotNull(split.displayString("account"))

    @Test
    fun deletingTheSplitTakesThePlaceOfItsPartsOwnDeletes() =
        withStoredBudget(records) { repository ->
            repository.enqueueWrite(delete(partIds.first()))
            repository.enqueueWrite(delete(SPLIT))
            assertEquals(0L, repository.readAccountBalance(BUDGET_ID, account))

            val sent = checkNotNull(repository.claimNextWrite(BUDGET_ID))
            assertEquals(OperationStatus.COMMITTED, send(sent))
            assertEquals(SPLIT, sent.recordId)
            assertNull(repository.claimNextWrite(BUDGET_ID))
            assertNull(reader.transaction(SPLIT))
            partIds.forEach { assertNull(reader.transaction(it)) }
        }

    @Test
    fun undoingTheDeleteOfTheSplitBringsEveryPartBack() =
        withStoredBudget(records) { repository ->
            repository.enqueueWrite(delete(partIds.first()))
            repository.enqueueWrite(delete(SPLIT))

            repository.discardWrite("op-$SPLIT")

            assertEquals(-1_000L, repository.readAccountBalance(BUDGET_ID, account))
            assertNull(repository.claimNextWrite(BUDGET_ID))
        }

    @Test
    fun aPartsDeleteOnItsWayStopsTheSplitFromBeingDeleted() =
        withStoredBudget(records) { repository ->
            repository.enqueueWrite(delete(partIds.first()))
            checkNotNull(repository.claimNextWrite(BUDGET_ID))

            assertFailsWith<LocalOperationConflictException> { repository.enqueueWrite(delete(SPLIT)) }
            assertEquals(-1_000L, repository.readAccountBalance(BUDGET_ID, account))
        }

    @Test
    fun aChangeToTheSplitWaitsForItsPartsDeletes() =
        withStoredBudget(records) { repository ->
            repository.enqueueWrite(delete(partIds.first()))

            assertFailsWith<LocalOperationConflictException> { repository.enqueueWrite(change(SPLIT, CLEARED)) }

            assertEquals(-1_000L, repository.readAccountBalance(BUDGET_ID, account))
            val record = checkNotNull(repository.findRecord(BUDGET_ID, "transaction", SPLIT))
            assertTrue(record.hasWaitingPart(setOf(partIds.first())))
            assertFalse(record.hasWaitingPart(setOf(SPLIT)))
            assertFalse(record.hasWaitingPart(emptySet()))
        }

    @Test
    fun aPartsNewCategoryAndAClearedSplitBothReachActual() =
        withStoredBudget(records) { repository ->
            val food = """{"category":"${actual.id("categories", "Groceries")}"}"""
            repository.enqueueWrite(change(partIds.first(), food))
            repository.enqueueWrite(change(SPLIT, CLEARED))

            repeat(2) { assertEquals(OperationStatus.COMMITTED, send(checkNotNull(repository.claimNextWrite(BUDGET_ID)))) }

            val part = checkNotNull(reader.transaction(partIds.first()))
            assertEquals(actual.id("categories", "Groceries"), part.displayString("category"))
            assertTrue(part.displayBoolean("cleared"))
            assertTrue(checkNotNull(reader.transaction(SPLIT)).displayBoolean("cleared"))
        }

    @Test
    fun formulasCountWhatBalancesCountOnceEveryPartIsDeleted() =
        withStoredBudget(records) { repository ->
            suspend fun formulaTotal() =
                repository
                    .readFormulaBudget(BUDGET_ID, "2026-11-30", WaitingEdits(), ActualRelease.newest)
                    .forCounting(emptyMap())
                    .transactions
                    .filterNot { it.isParent }
                    .sumOf { it.amountMinor }
            assertEquals(-1_000L, formulaTotal())

            repository.enqueueWrite(delete(partIds.first()))
            assertEquals(-400L, formulaTotal())
            repository.enqueueWrite(delete(partIds.last()))

            assertEquals(-1_000L, formulaTotal())
            assertEquals(-1_000L, repository.readAccountBalance(BUDGET_ID, account))
        }

    private fun synced(id: String): JsonObject {
        val checking = actual.id("accounts", "Checking")
        val patch =
            """{"account":"$checking","amount":-1000,"date":"2026-11-21","payee":null,"category":null,"notes":null,"cleared":false,""" +
                """"subtransactions":[{"amount":-600,"category":null},{"amount":-400,"category":null}]}"""
        val added = operations.submit("add", id, "create", json(patch), null)
        assertEquals(OperationStatus.COMMITTED, added.status, added.toString())
        return checkNotNull(reader.transaction(id))
    }

    private fun send(write: OutboxOperationEntity): OperationStatus {
        val base = json(checkNotNull(write.baseSnapshotJson))
        return operations.submit(write.operationId, write.recordId, write.action.lowercase(), json(write.patchJson), base).status
    }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun change(
        recordId: String,
        patch: String,
    ): LocalWriteRequest {
        val body = checkNotNull(reader.transaction(recordId))
        val changed = JsonObject(body + json(patch))
        return delete(recordId).copy(
            action = LocalWriteAction.UPDATE,
            patchJson = patch,
            optimisticJson = changed.toString(),
            optimisticProjection = changed.toProjection(),
        )
    }

    private fun delete(recordId: String) =
        LocalWriteRequest(
            operationId = "op-$recordId",
            idempotencyKey = "key-$recordId",
            budgetId = BUDGET_ID,
            recordType = "transaction",
            recordId = recordId,
            action = LocalWriteAction.DELETE,
            baseRevision = "r-$recordId",
            baseSnapshotJson = checkNotNull(reader.transaction(recordId)).toString(),
            patchJson = "{}",
            optimisticJson = null,
            createdAtEpochMs = 1L,
        )

    private companion object {
        const val BUDGET_ID = "budget"
        const val SPLIT = "7a0c4f52-6a56-4c0e-9d0f-2f6f1b6f7a01"
        const val CLEARED = """{"cleared":true}"""
    }
}
