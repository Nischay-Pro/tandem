package app.tandemforactual.ui.core.session.conflicts

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.InvalidLocalWriteException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.core.DELETED_RECORD_REVISION
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_conflict_another_difference
import app.tandemforactual.ui.generated.resources.session_conflict_changed_again
import app.tandemforactual.ui.generated.resources.session_conflict_confirmed_deletion
import app.tandemforactual.ui.generated.resources.session_conflict_confirmed_edit
import app.tandemforactual.ui.generated.resources.session_conflict_deleted
import app.tandemforactual.ui.generated.resources.session_conflict_kept_actual
import app.tandemforactual.ui.generated.resources.session_conflict_no_latest
import app.tandemforactual.ui.generated.resources.session_conflict_queued
import app.tandemforactual.ui.generated.resources.session_conflict_unconfirmed
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Test

class TransactionConflictResolutionTest {
    @Test
    fun keepingActualDiscardsTheEditOnlyAfterServerConfirmsTheConflict() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = false,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertTrue(sync.confirmationRequested)
            assertEquals("discarded", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(0, sync.syncCalls)
            assertEquals(uiText(Res.string.session_conflict_kept_actual), message)
        }

    @Test
    fun staleReviewCannotKeepAnEditOrDiscardItAfterActualChangesAgain() =
        runBlocking {
            listOf(true, false).forEach { keepDeviceVersion ->
                val store = FakeStore()
                val sync =
                    FakeSync(store) {
                        store.record = store.record.copy(remoteRevision = "revision-after-review")
                    }

                val message =
                    workflow(store, sync).resolve(
                        BUDGET,
                        CONFLICT_ID,
                        keepDeviceVersion = keepDeviceVersion,
                        encryptionPassword = null,
                        reviewedRevision = "revision-latest",
                    )

                assertEquals("conflict", store.writes[CONFLICT_ID]?.status)
                assertTrue(store.requests.isEmpty())
                assertEquals(uiText(Res.string.session_conflict_changed_again), message)
            }
        }

    @Test
    fun revisionChangingBetweenReviewAndQueueingKeepsTheOriginalConflict() =
        runBlocking {
            val store =
                FakeStore(
                    enqueueError =
                        InvalidLocalWriteException(
                            "The cached transaction has changed",
                        ),
                )
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("conflict", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(uiText(Res.string.session_conflict_changed_again), message)
        }

    @Test
    fun keepingActualWorksFromTheReviewedCopyWhileOffline() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store, confirmationResult = false)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = false,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("discarded", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(uiText(Res.string.session_conflict_kept_actual), message)
        }

    @Test
    fun keepingADeleteOfAHouseholdBillWhileOfflineQueuesItOnTopOfActualsNewerVersion() =
        runBlocking {
            val store = FakeStore(action = LocalWriteAction.DELETE.name)
            val sync = FakeSync(store, confirmationResult = false, syncResult = null, writeStatusAfterSync = null)

            val outcome =
                workflow(store, sync).resolveOutcome(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("superseded", store.writes[CONFLICT_ID]?.status)
            assertEquals("queued", store.writes[REPLACEMENT_ID]?.status)
            assertEquals("revision-latest", store.requests.single().baseRevision)
            assertEquals(ConflictResolutionOutcome(uiText(Res.string.session_conflict_queued), saved = true), outcome)
        }

    @Test
    fun keepingEditRebasesItsPatchOnTheLatestActualSnapshotAndConfirmsTheWrite() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            val request = store.requests.single()
            val rebased = Json.parseToJsonElement(checkNotNull(request.optimisticJson)).jsonObject
            assertEquals("revision-latest", request.baseRevision)
            assertEquals(store.record.remoteJson, request.baseSnapshotJson)
            assertEquals("""{"amount":1200}""", request.patchJson)
            assertEquals(1200L, rebased.getValue("amount").jsonPrimitive.longOrNull)
            assertEquals("Actual’s newer note", rebased.getValue("notes").jsonPrimitive.content)
            assertEquals(CONFLICT_ID, request.supersedesConflictOperationId)
            assertEquals("superseded", store.writes[CONFLICT_ID]?.status)
            assertEquals("committed", store.writes[REPLACEMENT_ID]?.status)
            assertEquals(uiText(Res.string.session_conflict_confirmed_edit), message)
        }

    @Test
    fun generatedDisjointEditsNeverDropOneSidedFieldsDuringRebase() =
        runBlocking {
            val random = Random(322_2026)
            val patchableFields = listOf("amount", "date", "account", "category", "payee", "notes", "cleared")

            repeat(64) { sample ->
                val suffix = random.nextInt(1, 1_000_000)
                val baseAmount = random.nextLong(1_000L, 1_000_000L)
                val baseCleared = random.nextBoolean()
                val generated = GeneratedEdit(sample, suffix, baseAmount, baseCleared)
                val latestActual = generated.latestActual()
                val originalSnapshot = generated.originalSnapshot(latestActual)
                val changedFields =
                    patchableFields
                        .filter { random.nextBoolean() }
                        .ifEmpty { listOf(patchableFields[sample % patchableFields.size]) }
                val patch = generated.devicePatch(changedFields)
                val store = FakeStore()
                store.record = store.record.copy(remoteJson = latestActual.toString())
                store.writes[CONFLICT_ID] =
                    checkNotNull(store.writes[CONFLICT_ID]).copy(
                        baseSnapshotJson = originalSnapshot.toString(),
                        patchJson = patch.toString(),
                    )

                workflow(store, FakeSync(store)).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

                val rebased = Json.parseToJsonElement(checkNotNull(store.requests.single().optimisticJson)).jsonObject
                latestActual.keys.forEach { field ->
                    assertEquals(
                        patch[field] ?: latestActual.getValue(field),
                        rebased[field],
                        "seed=3222026 sample=$sample field=$field changed=${field in changedFields}",
                    )
                }
            }
        }

    private class GeneratedEdit(
        sample: Int,
        private val suffix: Int,
        private val baseAmount: Long,
        private val baseCleared: Boolean,
    ) {
        private val day = (sample % 27 + 1).toString().padStart(2, '0')

        fun latestActual(): JsonObject =
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive("transaction-1"),
                    "amount" to JsonPrimitive(baseAmount),
                    "date" to JsonPrimitive("2026-11-$day"),
                    "account" to JsonPrimitive("actual-account-$suffix"),
                    "category" to JsonPrimitive("actual-category-$suffix"),
                    "payee" to JsonPrimitive("actual-payee-$suffix"),
                    "month" to JsonPrimitive("2026-11"),
                    "notes" to JsonPrimitive("Actual note $suffix"),
                    "cleared" to JsonPrimitive(baseCleared),
                ),
            )

        fun originalSnapshot(latestActual: JsonObject): JsonObject =
            JsonObject(
                latestActual +
                    mapOf(
                        "amount" to JsonPrimitive(baseAmount + 1),
                        "date" to JsonPrimitive("2026-10-$day"),
                        "account" to JsonPrimitive("original-account-$suffix"),
                        "category" to JsonPrimitive("original-category-$suffix"),
                        "payee" to JsonPrimitive("original-payee-$suffix"),
                        "notes" to JsonPrimitive("Original note $suffix"),
                        "cleared" to JsonPrimitive(!baseCleared),
                    ),
            )

        fun devicePatch(changedFields: List<String>): JsonObject =
            JsonObject(
                changedFields.associateWith { field ->
                    when (field) {
                        "amount" -> JsonPrimitive(baseAmount + 2)
                        "date" -> JsonPrimitive("2026-12-$day")
                        "account" -> JsonPrimitive("device-account-$suffix")
                        "category" -> JsonPrimitive("device-category-$suffix")
                        "payee" -> JsonPrimitive("device-payee-$suffix")
                        "notes" -> JsonPrimitive("Device note $suffix")
                        "cleared" -> JsonPrimitive(!baseCleared)
                        else -> error("Unexpected generated patch field: $field")
                    }
                },
            )
    }

    @Test
    fun keepingDeletionRetriesAgainstTheLatestActualRevision() =
        runBlocking {
            val store = FakeStore(action = LocalWriteAction.DELETE.name)
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            val request = store.requests.single()
            assertEquals(LocalWriteAction.DELETE, request.action)
            assertEquals("revision-latest", request.baseRevision)
            assertEquals("{}", request.patchJson)
            assertEquals(store.record.remoteJson, request.baseSnapshotJson)
            assertNull(request.optimisticJson)
            assertNull(request.optimisticProjection)
            assertEquals(uiText(Res.string.session_conflict_confirmed_deletion), message)
        }

    @Test
    fun alreadyDeletedTransactionClearsPendingDeletionWithoutAnotherWrite() =
        runBlocking {
            val store = FakeStore(action = LocalWriteAction.DELETE.name, remoteDeleted = true)
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("discarded", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(0, sync.syncCalls)
            assertEquals(uiText(Res.string.session_conflict_deleted), message)
        }

    @Test
    fun editCannotBeReappliedAfterActualDeletedTheTransaction() =
        runBlocking {
            val store = FakeStore(remoteDeleted = true)
            val sync = FakeSync(store)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("conflict", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(uiText(Res.string.session_conflict_no_latest), message)
        }

    @Test
    fun keepingActualDiscardsTheEditWhenActualDeletedTheTransaction() =
        runBlocking {
            val store = FakeStore(remoteDeleted = true)
            store.record = store.record.copy(remoteRevision = null)
            val sync = FakeSync(store)

            assertEquals(DELETED_RECORD_REVISION, conflictReviewRevision(store.record))
            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = false,
                    encryptionPassword = null,
                    reviewedRevision = DELETED_RECORD_REVISION,
                )

            assertEquals("discarded", store.writes[CONFLICT_ID]?.status)
            assertTrue(store.requests.isEmpty())
            assertEquals(uiText(Res.string.session_conflict_kept_actual), message)
        }

    @Test
    fun aSecondConflictKeepsTheRebasedEditAvailableForReview() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store, writeStatusAfterSync = "conflict")

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("superseded", store.writes[CONFLICT_ID]?.status)
            assertEquals("conflict", store.writes[REPLACEMENT_ID]?.status)
            assertEquals(uiText(Res.string.session_conflict_another_difference), message)
        }

    @Test
    fun failedSyncLeavesTheRebasedEditQueuedAndSupersedesTheOldConflict() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store, syncResult = null, writeStatusAfterSync = null)

            val message =
                workflow(store, sync).resolve(
                    BUDGET,
                    CONFLICT_ID,
                    keepDeviceVersion = true,
                    encryptionPassword = null,
                    reviewedRevision = "revision-latest",
                )

            assertEquals("superseded", store.writes[CONFLICT_ID]?.status)
            assertEquals("queued", store.writes[REPLACEMENT_ID]?.status)
            assertEquals(uiText(Res.string.session_conflict_queued), message)
        }

    @Test
    fun aWriteStillQueuedAfterASuccessfulSyncIsReportedAsQueued() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store, writeStatusAfterSync = "queued")

            val outcome =
                workflow(store, sync).resolveOutcome(BUDGET, CONFLICT_ID, true, null, reviewedRevision = "revision-latest")

            assertEquals(ConflictResolutionOutcome(uiText(Res.string.session_conflict_queued), saved = true), outcome)
        }

    @Test
    fun aReplacementInAnUnknownStateIsNotReportedAsSaved() =
        runBlocking {
            val store = FakeStore()
            val sync = FakeSync(store, writeStatusAfterSync = "discarded")

            val outcome =
                workflow(store, sync).resolveOutcome(BUDGET, CONFLICT_ID, true, null, reviewedRevision = "revision-latest")

            assertEquals(ConflictResolutionOutcome(uiText(Res.string.session_conflict_unconfirmed), saved = false), outcome)
        }

    private fun workflow(
        store: FakeStore,
        sync: FakeSync,
    ) = TransactionConflictResolution(
        store = store,
        sync = sync,
        nowEpochMillis = { 123L },
        newOperationId = { REPLACEMENT_ID },
    )

    private inner class FakeStore(
        action: String = LocalWriteAction.UPDATE.name,
        remoteDeleted: Boolean = false,
        private val enqueueError: Exception? = null,
    ) : ConflictResolutionStore {
        val writes = mutableMapOf(CONFLICT_ID to conflictedWrite(action))
        val requests = mutableListOf<LocalWriteRequest>()
        var record = latestRecord(remoteDeleted)

        override suspend fun readPendingWrites(budgetId: String): List<OutboxOperationEntity> =
            writes.values.filter { it.budgetId == budgetId }

        override suspend fun findRecord(
            budgetId: String,
            recordType: String,
            recordId: String,
        ): BudgetRecordEntity? = record.takeIf { it.budgetId == budgetId && it.recordType == recordType && it.recordId == recordId }

        override suspend fun discardWrite(operationId: String) {
            writes[operationId] = checkNotNull(writes[operationId]).copy(status = "discarded")
        }

        override suspend fun enqueueWrite(request: LocalWriteRequest) {
            enqueueError?.let { throw it }
            if (request.action == LocalWriteAction.DELETE && (request.optimisticJson != null || request.optimisticProjection != null)) {
                throw InvalidLocalWriteException("Deletes cannot include an optimistic record")
            }
            requests += request
            request.supersedesConflictOperationId?.let { oldId ->
                writes[oldId] = checkNotNull(writes[oldId]).copy(status = "superseded")
            }
            writes[request.operationId] = request.toOutboxOperation()
        }

        override suspend fun findWrite(operationId: String): OutboxOperationEntity? = writes[operationId]
    }

    private inner class FakeSync(
        private val store: FakeStore,
        private val confirmationResult: Boolean = true,
        private val syncResult: BudgetSyncSummary? = successfulSync,
        private val writeStatusAfterSync: String? = "committed",
        private val onConfirm: () -> Unit = {},
    ) : ConflictResolutionSync {
        var confirmationRequested = false
        var syncCalls = 0

        override suspend fun confirmConflictWithServer(
            budgetId: String,
            operationId: String,
            encryptionPassword: String?,
        ): Boolean {
            confirmationRequested = true
            onConfirm()
            return confirmationResult
        }

        override suspend fun synchronize(
            budgetId: String,
            encryptionPassword: String?,
            retryQueuedBudgetMutations: Boolean,
        ): BudgetSyncSummary? {
            syncCalls += 1
            assertFalse(retryQueuedBudgetMutations)
            if (writeStatusAfterSync != null) {
                store.writes[REPLACEMENT_ID] =
                    checkNotNull(store.writes[REPLACEMENT_ID]).copy(status = writeStatusAfterSync)
            }
            return syncResult
        }
    }

    private fun conflictedWrite(action: String) =
        OutboxOperationEntity(
            operationId = CONFLICT_ID,
            idempotencyKey = "old-key",
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = "transaction-1",
            action = action,
            baseRevision = "revision-old",
            baseSnapshotJson = """{"id":"transaction-1","amount":1000}""",
            patchJson = if (action == LocalWriteAction.DELETE.name) "{}" else """{"amount":1200}""",
            optimisticJson = """{"id":"transaction-1","amount":1200}""",
            optimisticRecordDate = "2026-11-05",
            optimisticAccountId = "checking",
            optimisticCategoryId = "food",
            optimisticPayeeId = "market",
            optimisticAmountMinor = 1200L,
            optimisticBudgetMonth = "2026-11",
            status = "conflict",
            attemptCount = 1,
            serverOperationId = "server-operation-1",
            lastErrorCode = "concurrent-edit",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
        )

    private fun latestRecord(remoteDeleted: Boolean) =
        BudgetRecordEntity(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = "transaction-1",
            remoteJson =
                """{"id":"transaction-1","amount":1500,"date":"2026-11-05","account":"checking","category":"food","payee":"market","month":"2026-11","notes":"Actual’s newer note"}""",
            remoteRevision = "revision-latest",
            localJson = """{"id":"transaction-1","amount":1200}""",
            localDeleted = false,
            remoteDeleted = remoteDeleted,
            syncGeneration = "generation-1",
            recordDate = "2026-11-05",
            accountId = "checking",
            categoryId = "food",
            payeeId = "market",
            amountMinor = 1500L,
            budgetMonth = "2026-11",
        )

    private fun LocalWriteRequest.toOutboxOperation() =
        OutboxOperationEntity(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            budgetId = budgetId,
            recordType = recordType,
            recordId = recordId,
            action = action.name,
            baseRevision = baseRevision,
            baseSnapshotJson = baseSnapshotJson,
            patchJson = patchJson,
            optimisticJson = optimisticJson,
            optimisticRecordDate = optimisticProjection?.recordDate,
            optimisticAccountId = optimisticProjection?.accountId,
            optimisticCategoryId = optimisticProjection?.categoryId,
            optimisticPayeeId = optimisticProjection?.payeeId,
            optimisticAmountMinor = optimisticProjection?.amountMinor,
            optimisticBudgetMonth = optimisticProjection?.budgetMonth,
            status = "queued",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = createdAtEpochMs,
        )

    companion object {
        private const val CONFLICT_ID = "conflict-operation"
        private const val REPLACEMENT_ID = "replacement-operation"
        private val successfulSync = BudgetSyncSummary(false, 0, 0, 1, 0, 0, 0)
    }
}
