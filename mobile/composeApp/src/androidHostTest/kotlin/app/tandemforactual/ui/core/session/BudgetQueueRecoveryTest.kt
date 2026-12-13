package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.BUDGET_GROUP_ORDER_SCOPE
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.correctRejectedCategoryRename
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupCreate
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.feature.sync.canOfferUncertainWriteRecoveryActions
import app.tandemforactual.ui.feature.sync.isBudgetMutationReviewable
import app.tandemforactual.ui.feature.sync.isUncertainWriteOperationNotFound
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_edit_discarded
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import app.tandemforactual.ui.generated.resources.session_sync_failed_saved_copy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetQueueRecoveryTest {
    @Test
    fun activityRefreshKeepsOnePageAndCapsLargeLists() {
        assertEquals(50, activityTransactionRefreshLimit(0))
        assertEquals(50, activityTransactionRefreshLimit(50))
        assertEquals(125, activityTransactionRefreshLimit(125))
        assertEquals(200, activityTransactionRefreshLimit(5_000))
    }

    @Test
    fun activityRefreshPreservesFiveThousandLoadedRowsAndUpdatesTheNewestPage() {
        val previousRecords =
            (1..5_000).map { index ->
                activityTransaction("transaction-${index.toString().padStart(4, '0')}", "2026-11-09", index.toLong())
            }
        val newest = activityTransaction("new", "2026-11-10", 0)
        val refreshedPage = listOf(newest) + previousRecords.take(199).map { it.copy(amountMinor = -1) }
        val merged =
            mergeRefreshedActivityTransactions(
                previouslyLoaded = previousRecords,
                refreshedPage = refreshedPage,
            )

        assertEquals(5_001, merged.size)
        assertEquals("new", merged.first().recordId)
        assertEquals("transaction-0001", merged[1].recordId)
        assertEquals(-1L, merged[1].amountMinor)
        assertEquals("transaction-5000", merged.last().recordId)
        assertEquals(5_001, merged.map(BudgetRecordEntity::recordId).toSet().size)
    }

    @Test
    fun activityRefreshDropsDeletedRowsButKeepsOlderPages() {
        val loaded = (1..6).map { index -> activityTransaction("transaction-$index", "2026-11-0$index", index.toLong()) }.reversed()
        val withoutFive = loaded.filterNot { it.recordId == "transaction-5" }

        val partial = mergeRefreshedActivityTransactions(loaded, withoutFive.take(3))
        assertEquals(
            listOf("transaction-6", "transaction-4", "transaction-3", "transaction-2", "transaction-1"),
            partial.map { it.recordId },
        )

        val complete = mergeRefreshedActivityTransactions(loaded, withoutFive.take(2), pageIsComplete = true)
        assertEquals(listOf("transaction-6", "transaction-4"), complete.map { it.recordId })
        assertEquals(loaded.map { it.recordId }, mergeRefreshedActivityTransactions(loaded, emptyList()).map { it.recordId })
    }

    @Test
    fun uncertainWriteScreenOffersRecoveryActionsAfterACompletedStatusCheck() {
        assertFalse(
            canOfferUncertainWriteRecoveryActions(
                "uncertain",
                statusCheckFinished = false,
            ),
        )
        assertTrue(
            canOfferUncertainWriteRecoveryActions(
                "uncertain",
                statusCheckFinished = true,
            ),
        )
        assertFalse(
            canOfferUncertainWriteRecoveryActions(
                "queued",
                statusCheckFinished = true,
            ),
        )
        assertFalse(
            canOfferUncertainWriteRecoveryActions(
                "committed",
                statusCheckFinished = true,
            ),
        )
        assertFalse(
            canOfferUncertainWriteRecoveryActions(
                "conflict",
                statusCheckFinished = true,
            ),
        )
        assertTrue(isUncertainWriteOperationNotFound("operation_not_found"))
        assertFalse(isUncertainWriteOperationNotFound("http-404"))
    }

    @Test
    fun discardingAnUncertainWriteDoesNotClaimActualWasUnchanged() {
        assertEquals(uiText(Res.string.session_pending_change_removed_uncertain), discardedPendingWriteMessage("uncertain"))
        assertEquals(uiText(Res.string.session_edit_discarded), discardedPendingWriteMessage("queued"))
    }

    @Test
    fun discardingAnUncertainBudgetMutationRemovesItLocallyWithoutRetrying() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val mutation =
                    QueuedBudgetReorder(
                        budgetId = "budget-1",
                        scopeId = "category-1",
                        kind = BudgetReorderKind.SET_CATEGORY_CARRYOVER,
                        itemId = "category-1",
                        targetId = null,
                        desiredOrder = emptyList(),
                        encryptionPassword = null,
                        operationId = "uncertain-carryover",
                    )
                val queueState = BudgetReorderQueueState().enqueue(mutation)
                repository.replaceBudgetMutationQueue(
                    listOf(budgetMutationItem(mutation)),
                    encodeBudgetReorderQueueMetadata(queueState),
                )
                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                repository.markBudgetMutationUncertain(mutation.operationId, "operation_uncertain")
                val session = TandemMobileSession(TandemApiClient(), database, { 200L })

                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                assertEquals(
                    listOf(mutation.operationId),
                    session.budgetQueue.budgetReorderMovesFor("budget-1", "category-1").map { it.operationId },
                )

                session.conflicts.discardWrite("budget-1", mutation.operationId)

                assertEquals("discarded", repository.findWrite(mutation.operationId)?.status)
                assertFalse(isBudgetMutationReviewable(repository.findWrite(mutation.operationId)?.status.orEmpty()))
                assertTrue(session.budgetQueue.budgetReorderMovesFor("budget-1", "category-1").isEmpty())
                assertTrue(repository.readBudgetMutationQueue().items.isEmpty())
                assertEquals(uiText(Res.string.session_pending_change_removed_uncertain), session.transactionWriteMessage)
            } finally {
                database.close()
            }
        }

    @Test
    fun removingAPendingChangeThatStartedSyncingReportsItInsteadOfCrashing() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "create-1",
                        idempotencyKey = "create-key-1",
                        budgetId = "budget-1",
                        recordType = "transaction",
                        recordId = "txn-new",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshotJson = null,
                        patchJson = """{"id":"txn-new","amount":500}""",
                        optimisticJson = """{"id":"txn-new","amount":500}""",
                        createdAtEpochMs = 100L,
                        optimisticProjection = LocalRecordProjection("2026-11-01", "checking", null, null, 500L, null),
                    ),
                )
                assertEquals("create-1", repository.claimNextWrite("budget-1")?.operationId)
                val session = TandemMobileSession(TandemApiClient(), database, { 200L })
                val startedSyncing = uiText(Res.string.session_discard_started_syncing)

                session.conflicts.discardWrite("budget-1", "create-1")

                assertEquals("sending", repository.findWrite("create-1")?.status)
                assertEquals(startedSyncing, session.transactionWriteMessage)

                session.conflicts.discardWrite("budget-1", "missing-operation")

                assertEquals(startedSyncing, session.transactionWriteMessage)
            } finally {
                database.close()
            }
        }

    @Test
    fun queueUpdatesWaitForAnEnqueueThatIsStillBeingSaved() =
        runBlocking {
            val persistence = InMemoryBudgetMutationQueuePersistence()
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 10L },
                    budgetMutationQueuePersistenceOverride = persistence,
                )
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            val otherMove =
                QueuedBudgetReorder(
                    budgetId = "budget-1",
                    scopeId = "group-1",
                    kind = BudgetReorderKind.HIDE_CATEGORY,
                    itemId = "category-1",
                    targetId = null,
                    desiredOrder = listOf("category-1"),
                    encryptionPassword = null,
                    operationId = "other-move",
                )
            val gate = CompletableDeferred<Unit>()
            persistence.replaceGate = gate

            val enqueue =
                async(Dispatchers.Default) {
                    session.budgetQueue.enqueueBudgetCategoryGroupCreate("budget-1", "Travel", false, emptyList(), null)
                }
            persistence.replaceStarted.await()
            val update =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    session.budgetQueue.updateBudgetReorderQueue { it.enqueue(otherMove) }
                }

            val queue = session.budgetQueue
            assertTrue(queue.budgetReorderQueue.moves.isEmpty())
            gate.complete(Unit)
            assertNotNull(enqueue.await())
            update.join()

            assertEquals(
                listOf("CREATE_CATEGORY_GROUP", "HIDE_CATEGORY"),
                queue.budgetReorderQueue.moves.map { it.kind.name },
            )
        }

    @Test
    fun budgetQueueReadFailureAgainstRoomDoesNotOverwriteSavedChangesAndCanRetry() =
        runBlocking {
            val savedMove =
                QueuedBudgetReorder(
                    budgetId = "budget-1",
                    scopeId = "group-1",
                    kind = BudgetReorderKind.CATEGORY,
                    itemId = "category-1",
                    targetId = null,
                    desiredOrder = listOf("category-1"),
                    encryptionPassword = null,
                    operationId = "operation-1",
                )
            val savedState = BudgetReorderQueueState().enqueue(savedMove)
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 10L }
                repository.replaceBudgetMutationQueue(
                    listOf(budgetMutationItem(savedMove)),
                    encodeBudgetReorderQueueMetadata(savedState),
                )
                var failNextRead = true
                val persistence =
                    object : BudgetMutationQueuePersistence {
                        override suspend fun read(): LocalBudgetMutationQueueSnapshot {
                            if (failNextRead) {
                                failNextRead = false
                                error("temporary local read failure")
                            }
                            return repository.readBudgetMutationQueue()
                        }

                        override suspend fun replace(
                            items: List<LocalBudgetMutationOutboxItem>,
                            metadataJson: String,
                            supersededOperationIds: Set<String>,
                        ) = repository.replaceBudgetMutationQueue(items, metadataJson, supersededOperationIds)
                    }
                val session =
                    TandemMobileSession(
                        apiClient = TandemApiClient(),
                        database = null,
                        nowEpochMillis = { 20L },
                        budgetMutationQueuePersistenceOverride = persistence,
                    )

                assertFalse(session.budgetQueue.restoreBudgetReorderQueue())
                assertEquals(listOf("operation-1"), repository.readBudgetMutationQueue().items.map { it.operationId })

                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                assertEquals(
                    listOf("operation-1"),
                    session.budgetQueue.budgetReorderMovesFor("budget-1", "group-1").map { it.operationId },
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun localDatabaseFailureDuringSyncDoesNotReportActualAsUnreachable() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 20L })
                session.markServerReachable(true)
                database.close()

                assertNull(session.synchronize("budget-1", null, false, null, false, false))

                assertTrue(session.isServerReachable)
                assertEquals(uiText(Res.string.session_sync_failed_saved_copy), session.syncError)
                assertEquals("sync-request-failed", session.syncPresentation.errorCode)
            } finally {
                runCatching { database.close() }
            }
        }

    @Test
    fun restoresBudgetMutationOrderFromMetadataInsteadOfDeviceClock() =
        runBlocking {
            val firstMove =
                QueuedBudgetReorder(
                    budgetId = "budget-1",
                    scopeId = "group-1",
                    kind = BudgetReorderKind.CATEGORY,
                    itemId = "category-1",
                    targetId = null,
                    desiredOrder = listOf("category-1", "category-2"),
                    encryptionPassword = null,
                    operationId = "first-operation",
                )
            val secondMove =
                firstMove.copy(
                    itemId = "category-2",
                    operationId = "second-operation",
                )
            val savedState = BudgetReorderQueueState().enqueue(firstMove).enqueue(secondMove)
            val persistence =
                InMemoryBudgetMutationQueuePersistence(
                    items =
                        listOf(
                            budgetMutationItem(secondMove).copy(createdAtEpochMs = 1L),
                            budgetMutationItem(firstMove).copy(createdAtEpochMs = 2L),
                        ),
                    metadataJson = encodeBudgetReorderQueueMetadata(savedState),
                )
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 10L },
                    budgetMutationQueuePersistenceOverride = persistence,
                )

            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())

            assertEquals(
                listOf("first-operation", "second-operation"),
                session.budgetQueue.budgetReorderMovesFor("budget-1", "group-1").map { it.operationId },
            )
        }

    @Test
    fun aQueueThatIsNotLoadedNeverOverwritesTheSavedEdits() =
        runBlocking {
            val move =
                QueuedBudgetReorder(
                    budgetId = "budget-1",
                    scopeId = "group-1",
                    kind = BudgetReorderKind.CATEGORY,
                    itemId = "category-1",
                    targetId = null,
                    desiredOrder = listOf("category-1"),
                    encryptionPassword = null,
                    operationId = "saved-operation",
                )
            val persistence = InMemoryBudgetMutationQueuePersistence(items = listOf(budgetMutationItem(move)))
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 10L },
                    budgetMutationQueuePersistenceOverride = persistence,
                )

            session.budgetQueue.persistCurrentBudgetReorderQueue()

            assertEquals(0, persistence.replaceCount)
            assertEquals(listOf("saved-operation"), persistence.items.map { it.operationId })
        }

    @Test
    fun budgetMutationIsPersistedBeforeEnqueueReturnsAndRestoresInANewSession() =
        runBlocking {
            val persistence = InMemoryBudgetMutationQueuePersistence()
            val originalSession =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 10L },
                    budgetMutationQueuePersistenceOverride = persistence,
                )

            val localGroupId = originalSession.budgetQueue.enqueueBudgetCategoryGroupCreate("budget-1", "Travel", false, emptyList(), null)

            assertTrue(localGroupId != null)
            assertEquals(1, persistence.items.size)
            assertEquals("CREATE_CATEGORY_GROUP", persistence.items.single().action)

            val restartedSession =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 20L },
                    budgetMutationQueuePersistenceOverride = persistence,
                )
            assertTrue(restartedSession.budgetQueue.restoreBudgetReorderQueue())
            assertEquals(1, restartedSession.budgetQueue.budgetReorderMovesFor("budget-1", BUDGET_GROUP_ORDER_SCOPE).size)
        }

    @Test
    fun rejectedCategoryRenameCanBeCorrectedAndQueuedWithoutAConnection() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val initialQueue = BudgetReorderQueueState().enqueue(rejectedRename).enqueue(laterChange)
                repository.replaceBudgetMutationQueue(
                    listOf(budgetMutationItem(rejectedRename), budgetMutationItem(laterChange)),
                    encodeBudgetReorderQueueMetadata(initialQueue),
                )
                assertTrue(repository.beginBudgetMutation(rejectedRename.operationId))
                repository.markBudgetMutationRejected(rejectedRename.operationId, "operation_rejected")
                val afterRejection = initialQueue.failHead(rejectedRename, "Actual rejected the name.".asUiText())
                repository.replaceBudgetMutationQueue(
                    listOf(budgetMutationItem(laterChange).copy(createdAtEpochMs = 101L)),
                    encodeBudgetReorderQueueMetadata(afterRejection),
                )
                val session = TandemMobileSession(TandemApiClient(), database, { 200L })

                assertTrue(
                    session.budgetQueue.correctRejectedCategoryRename(
                        budgetId = "budget-1",
                        operationId = rejectedRename.operationId,
                        correctedName = "Home",
                        encryptionPassword = null,
                    ),
                )

                val pending = repository.readPendingWrites("budget-1")
                val replacement = pending.single { it.status == "queued" && it.action == "RENAME_CATEGORY" }
                val corrected = decodeBudgetReorderQueue(replacement.patchJson).moves.single()
                assertEquals("superseded", pending.single { it.operationId == rejectedRename.operationId }.status)
                assertEquals("Home", corrected.name)
                assertTrue(corrected.refreshBeforeSend)
                assertTrue(replacement.operationId != rejectedRename.operationId)
                assertEquals(
                    listOf(replacement.operationId, laterChange.operationId),
                    session.budgetQueue.pendingBudgetMutationsFor("budget-1").map { it.operationId },
                )
            } finally {
                database.close()
            }
        }

    private val rejectedRename =
        QueuedBudgetReorder(
            budgetId = "budget-1",
            scopeId = "category-groceries",
            kind = BudgetReorderKind.RENAME_CATEGORY,
            itemId = "groceries",
            targetId = null,
            desiredOrder = emptyList(),
            encryptionPassword = null,
            name = "Household",
            operationId = "rejected-rename",
        )

    private val laterChange =
        QueuedBudgetReorder(
            budgetId = "budget-1",
            scopeId = "utilities",
            kind = BudgetReorderKind.HIDE_CATEGORY,
            itemId = "phone",
            targetId = null,
            desiredOrder = listOf("phone"),
            encryptionPassword = null,
            operationId = "later-change",
        )
}
