package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.WaitingPostedBillException
import app.tandemforactual.data.store.WaitingTransferSideException
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.feedback.recordBudgetActionOutcome
import app.tandemforactual.ui.core.session.transactions.bulkMessage
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_amount_largest
import app.tandemforactual.ui.generated.resources.session_budget_action_busy
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_bulk_marked_cleared
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.session_sync_open_budget_first
import app.tandemforactual.ui.generated.resources.session_transaction_posted_bill_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_status_unknown
import app.tandemforactual.ui.generated.resources.session_transaction_syncing
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting_unnamed
import app.tandemforactual.ui.generated.resources.session_transaction_waiting_to_sync
import app.tandemforactual.ui.generated.resources.transactions_date_before_minimum
import app.tandemforactual.ui.generated.resources.transactions_date_confirm_future
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionWriteRulesTest {
    @Test
    fun waitingTransactionEditUsesTheSpecificSyncMessage() {
        assertEquals(
            uiText(Res.string.session_transaction_waiting_to_sync),
            pendingTransactionEditMessage(),
        )
        assertEquals(
            uiText(Res.string.session_transaction_status_unknown),
            blockedTransactionEditMessage("uncertain"),
        )
        assertEquals(
            uiText(Res.string.session_transaction_syncing),
            blockedTransactionEditMessage("sending"),
        )
    }

    @Test
    fun aBillWaitingToSyncHasItsOwnMessageAndBulkSaysHowManyWereLeftOut() {
        assertEquals(uiText(Res.string.session_transaction_posted_bill_waiting), postedBillWaitingMessage())
        assertEquals(postedBillWaitingMessage(), conflictMessage(WaitingPostedBillException()))
        assertEquals(pendingTransactionEditMessage(), conflictMessage(LocalOperationConflictException()))
        assertEquals(
            uiText(
                Res.string.session_bulk_message_left_out,
                bulkMessage(uiText(Res.string.session_bulk_marked_cleared), 2, 0),
                pluralUiText(Res.plurals.session_bulk_transaction_count, 1, formatInteger(1)),
            ),
            bulkMessage(uiText(Res.string.session_bulk_marked_cleared), 2, 0, 1),
        )
    }

    @Test
    fun theOtherSideOfAWaitingTransferNamesTheTransferThatCanBeChanged() {
        assertEquals(
            uiText(Res.string.session_transaction_transfer_side_waiting, "Joint checking"),
            conflictMessage(WaitingTransferSideException("t1", "Joint checking")),
        )
        assertEquals(
            uiText(Res.string.session_transaction_transfer_side_waiting_unnamed),
            conflictMessage(WaitingTransferSideException("t1", null)),
        )
        assertEquals(transferSideWaitingMessage(null), conflictMessage(WaitingTransferSideException("t1", null)))
    }

    @Test
    fun aSelectionLeavesOutBillsAndOtherSidesButKeepsASideWhoseTransferIsSelectedToo() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }

                fun record(
                    type: String,
                    id: String,
                    body: String,
                ) = RemoteBudgetRecord("budget-1", type, id, "revision-1", body, "generation-1")
                repository.applyFullSnapshot(
                    "budget-1",
                    "generation-1",
                    "cursor-1",
                    null,
                    listOf(
                        record("account", "checking", """{"id":"checking"}"""),
                        record("payee", "to-savings", """{"id":"to-savings","transfer_acct":"savings"}"""),
                    ),
                )
                val body = """{"id":"t1","account":"checking","amount":-100,"date":"2026-10-01","payee":"to-savings"}"""
                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "op-t1",
                        idempotencyKey = "key-t1",
                        budgetId = "budget-1",
                        recordType = "transaction",
                        recordId = "t1",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshotJson = null,
                        patchJson = body,
                        optimisticJson = body,
                        createdAtEpochMs = 1L,
                        optimisticProjection = LocalRecordProjection("2026-10-01", "checking", null, "to-savings", -100L, null),
                    ),
                )

                val alone = repository.waitingSelection("budget-1", listOf("t1-transfer", "other"))
                assertEquals(setOf("t1-transfer"), alone.leftOut)
                assertEquals(setOf("t1-transfer"), alone.sides)
                assertEquals(emptySet(), alone.bills)
                val together = repository.waitingSelection("budget-1", listOf("t1", "t1-transfer"))
                assertEquals(emptySet(), together.leftOut)
                assertEquals(setOf("t1-transfer"), together.together)
            } finally {
                database.close()
            }
        }

    @Test
    fun savingAnEditCannotReplaceAConflictedTransactionWrite() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = true)
                val conflicted = assertNotNull(repository.readPendingWrites("budget-1").singleOrNull())
                database.outboxDao().put(conflicted.copy(status = "conflict", attemptCount = 1))
                val credential = storedSession("https://old.example.test", "principal-old")
                val session =
                    TandemMobileSession(
                        apiClient = TandemApiClient(),
                        database = database,
                        nowEpochMillis = { 1_000L },
                        credentialStore = memoryCredentialStore(credential),
                    )
                session.restoreStoredSession()

                val saved =
                    session.transactions.updateTransaction(
                        budgetId = "budget-1",
                        transactionId = "txn-1",
                        amountText = "12.00",
                        notes = "changed while conflict is waiting",
                        originalAmountMinor = 1_100L,
                        transactionType = "Spending",
                    )

                assertFalse(saved)
                assertEquals(blockedTransactionEditMessage("conflict"), session.transactionWriteMessage)
                assertEquals(conflicted.operationId, repository.readPendingWrites("budget-1").single().operationId)
                assertEquals("conflict", repository.findWrite(conflicted.operationId)?.status)
                assertEquals(
                    """{"id":"txn-1","amount":1100,"account":"checking"}""",
                    repository.findRecord("budget-1", "transaction", "txn-1")?.localJson,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun revertingToActualDiscardsOnlyAnUnsentQueuedUpdate() {
        val queuedUpdate = pendingTransactionWrite()

        assertEquals("operation-1", queuedTransactionEditToDiscardForNoOp(listOf(queuedUpdate), editingLocalCreate = false))
        assertNull(queuedTransactionEditToDiscardForNoOp(listOf(queuedUpdate), editingLocalCreate = true))
        assertNull(
            queuedTransactionEditToDiscardForNoOp(
                listOf(queuedUpdate.copy(serverOperationId = "server-operation-1")),
                editingLocalCreate = false,
            ),
        )
        assertNull(
            queuedTransactionEditToDiscardForNoOp(
                listOf(queuedUpdate.copy(status = "sending")),
                editingLocalCreate = false,
            ),
        )
    }

    @Test
    fun localCreateCanBeEditedAfterPreSubmissionFailureButNotWhileSentOrUncertain() {
        val queuedCreate = pendingTransactionWrite(action = "CREATE").copy(attemptCount = 1)

        assertEquals(queuedCreate.operationId, queuedTransactionCreateToEdit(listOf(queuedCreate))?.operationId)
        assertNull(queuedTransactionCreateToEdit(listOf(queuedCreate.copy(status = "sending"))))
        assertNull(queuedTransactionCreateToEdit(listOf(queuedCreate.copy(status = "uncertain"))))
        assertNull(
            queuedTransactionCreateToEdit(listOf(queuedCreate.copy(serverOperationId = "server-operation-1"))),
        )
    }

    @Test
    fun transactionEditPatchIncludesPayeeCategoryDateAndAccountChanges() {
        val base =
            Json
                .parseToJsonElement(
                    """{"account":"account-1","amount":-1200,"date":"2026-11-01","payee":"payee-1","category":"category-1","notes":"before"}""",
                ).jsonObject

        val patch =
            buildTransactionEditPatch(
                base = base,
                signedAmount = -1_200,
                fallbackCurrentAmount = -1_200,
                notes = "after",
                details = TransactionEditDetails("account-2", "payee-2", "category-2", "2026-11-05"),
            )

        assertEquals("account-2", patch.getValue("account").jsonPrimitive.content)
        assertEquals("payee-2", patch.getValue("payee").jsonPrimitive.content)
        assertEquals("category-2", patch.getValue("category").jsonPrimitive.content)
        assertEquals("2026-11-05", patch.getValue("date").jsonPrimitive.content)
        assertEquals("after", patch.getValue("notes").jsonPrimitive.content)
    }

    @Test
    fun transactionEditPatchCanClearOptionalFields() {
        val base =
            Json
                .parseToJsonElement(
                    """{"account":"account-1","amount":100,"date":"2026-11-01","payee":"payee-1","category":"category-1"}""",
                ).jsonObject

        val patch =
            buildTransactionEditPatch(
                base = base,
                signedAmount = 100,
                fallbackCurrentAmount = 0,
                notes = "",
                details = TransactionEditDetails("account-1", null, null, "2026-11-01"),
            )

        assertEquals(
            JsonObject(mapOf("payee" to kotlinx.serialization.json.JsonNull, "category" to kotlinx.serialization.json.JsonNull)),
            patch,
        )
    }

    @Test
    fun transactionWritesRejectAmountsAboveTheApiLimitBeforeStorageAccess() =
        runBlocking {
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                )
            val overLimit = formatAmount(MAX_TRANSACTION_AMOUNT_MINOR_UNITS + 1)

            session.transactions.updateTransaction("budget-1", "transaction-1", overLimit, "note", -100, "Spending")
            assertEquals(Res.string.session_amount_largest, (session.transactionWriteMessage as? UiText.Resource)?.resource)

            assertFalse(
                session.transactions.createTransaction(
                    "budget-1",
                    "account-1",
                    null,
                    null,
                    overLimit,
                    "2026-05-14",
                    "note",
                    null,
                ),
            )
            assertEquals(Res.string.session_amount_largest, (session.transactionWriteMessage as? UiText.Resource)?.resource)
        }

    @Test
    fun newAndEditedTransactionWritesEnforceMinimumAndConfirmFutureDatesBeforeStorageAccess() =
        runBlocking {
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                    currentDateIso = { "2026-11-10" },
                )

            assertFalse(session.createOnDate("1990-01-01"))
            assertEquals(
                uiText(Res.string.transactions_date_before_minimum, displayTransactionDate("1995-01-01")),
                session.transactionWriteMessage,
            )

            assertFalse(session.updateToDate("1990-01-01"))
            assertEquals(
                uiText(Res.string.transactions_date_before_minimum, displayTransactionDate("1995-01-01")),
                session.transactionWriteMessage,
            )

            for (futureDate in listOf("2036-11-11", "2062-03-04")) {
                for (create in listOf(true, false)) {
                    if (create) {
                        assertFalse(session.createOnDate(futureDate))
                    } else {
                        assertFalse(session.updateToDate(futureDate))
                    }
                    assertEquals(uiText(Res.string.transactions_date_confirm_future), session.transactionWriteMessage)
                }
            }

            assertFalse(session.createOnDate("2036-11-11", confirmedFutureDate = "2036-11-11"))
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(session.updateToDate("2027-11-11", confirmedFutureDate = "2027-11-11"))
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(session.createOnDate("2062-03-04", confirmedFutureDate = "2062-03-04"))
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(session.updateToDate("2062-03-04", confirmedFutureDate = "2062-03-04"))
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)
        }

    @Test
    fun budgetEditsNotSentStayQueuedToRetry() =
        runBlocking {
            val session = TandemMobileSession(apiClient = TandemApiClient(), database = null, nowEpochMillis = { 0L })
            var ran = false

            suspend fun send(budgetId: String) =
                recordBudgetActionOutcome {
                    session.feedback.performBudgetAction(
                        budgetId,
                        null,
                        "Couldn’t save.".asUiText(),
                    ) { ran = true }
                }

            val signedOut = send("budget-1")
            assertFalse(signedOut.first)
            assertTrue(signedOut.second.shouldRetry, "signed out")

            session.setReadOnlyMode(true)
            assertTrue(send("budget-1").second.shouldRetry, "read-only")
            session.setReadOnlyMode(false)

            assertTrue(send("").second.shouldRetry, "no budget open")
            assertFalse(ran)
        }

    @Test
    fun aBudgetActionTappedWhileAnotherIsSavingSaysSoAndKeepsTheRunningOutcome() =
        runBlocking {
            val session = TandemMobileSession(apiClient = TandemApiClient(), database = null, nowEpochMillis = { 0L })
            val route = AppRouteEntry(AppRoute.BUDGET, 1)
            session.feedback.setBudgetActionRoute(route)
            session.feedback.budgetActionWasAppliedButRefreshFailed = true
            session.feedback.isPerformingBudgetAction = true
            var ran = false

            val queued =
                recordBudgetActionOutcome {
                    session.feedback.performBudgetAction(
                        "budget-1",
                        null,
                        "Couldn’t save.".asUiText(),
                    ) { ran = true }
                }
            assertFalse(queued.first)
            assertTrue(queued.second.shouldRetry)
            assertNull(session.feedback.budgetActionMessage)

            assertFalse(session.feedback.performBudgetAction("budget-1", null, "Couldn’t save.".asUiText()) { ran = true })
            assertEquals(uiText(Res.string.session_budget_action_busy), session.feedback.budgetActionMessage)
            assertEquals(InlineMessageKind.INFO, session.feedback.budgetActionMessageKind)
            assertTrue(session.feedback.budgetActionWasAppliedButRefreshFailed)
            assertFalse(ran)
        }

    @Test
    fun aBudgetIsNeverSyncedIntoAnotherBudgetsEncryptedStore() =
        runBlocking {
            val main = newDatabase()
            val vault = newDatabase()
            try {
                val session = TandemMobileSession(apiClient = TandemApiClient(), database = main, nowEpochMillis = { 0L })
                session.bindEncryptedBudgetDatabase("encrypted-budget", vault)

                assertNull(session.synchronize("plain-budget", null, true, null, false, false))
                assertEquals(uiText(Res.string.session_sync_open_budget_first), session.syncError)
            } finally {
                main.close()
                vault.close()
            }
        }

    @Test
    fun readOnlyModeBlocksEveryTransactionWriteEntryPoint() =
        runBlocking {
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                )
            session.setReadOnlyMode(true)
            val readOnlyMessage = uiText(Res.string.session_read_only_mode)

            session.transactions.updateTransaction("budget-1", "transaction-1", "1.00", "note", -100, "Spending")
            assertEquals(readOnlyMessage, session.transactionWriteMessage)

            assertFalse(
                session.transactions.createTransaction(
                    "budget-1",
                    "account-1",
                    null,
                    null,
                    "1.00",
                    "2026-05-14",
                    "note",
                    null,
                ),
            )
            assertEquals(readOnlyMessage, session.transactionWriteMessage)

            session.conflicts.resolveConflict("budget-1", "operation-1", true, null, reviewedRevision = "revision-1")
            assertEquals(readOnlyMessage, session.transactionWriteMessage)

            session.conflicts.discardWrite("budget-1", "operation-1")
            assertEquals(readOnlyMessage, session.transactionWriteMessage)

            session.conflicts.retryUncertainWrite("budget-1", "operation-1", null)
            assertEquals(readOnlyMessage, session.transactionWriteMessage)
        }

    private suspend fun TandemMobileSession.createOnDate(
        date: String,
        confirmedFutureDate: String? = null,
    ) = transactions.createTransaction(
        "budget-1",
        "account-1",
        null,
        null,
        "1.00",
        date,
        "note",
        null,
        confirmedFutureDate = confirmedFutureDate,
    )

    private suspend fun TandemMobileSession.updateToDate(
        date: String,
        confirmedFutureDate: String? = null,
    ) = transactions.updateTransaction(
        budgetId = "budget-1",
        transactionId = "transaction-1",
        amountText = "1.00",
        notes = "note",
        originalAmountMinor = -100,
        transactionType = "Spending",
        accountId = "account-1",
        date = date,
        updateDetails = true,
        confirmedFutureDate = confirmedFutureDate,
    )
}
