package app.tandemforactual.ui.core.session
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.accountRecordsWithPendingCreates
import app.tandemforactual.ui.core.session.budget.applyBudgetTemplate
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.closeBudgetAccount
import app.tandemforactual.ui.core.session.budget.copyBudgetMonth
import app.tandemforactual.ui.core.session.budget.correctRejectedCategoryRename
import app.tandemforactual.ui.core.session.budget.createBudgetAccount
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupCreate
import app.tandemforactual.ui.core.session.budget.holdBudgetForNextMonth
import app.tandemforactual.ui.core.session.budget.importStatementTransactions
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budget.moveBudgetAccount
import app.tandemforactual.ui.core.session.budget.moveBudgetMoney
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.renameBudgetAccount
import app.tandemforactual.ui.core.session.budget.reopenBudgetAccount
import app.tandemforactual.ui.core.session.budget.resetBudgetHold
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.setBudgetAccountNote
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryAmount
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryCarryover
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryGroupNote
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.session.budget.setBudgetMonthNote
import app.tandemforactual.ui.core.session.budget.statementLedger
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.feedback.recordBudgetActionOutcome
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.feature.budget.components.BudgetMonthTarget
import app.tandemforactual.ui.feature.budget.components.MoneyMove
import app.tandemforactual.ui.feature.budget.components.applyMoneyMove
import app.tandemforactual.ui.feature.budget.components.restoreHeldAmount
import app.tandemforactual.ui.feature.sync.canOfferUncertainWriteRecoveryActions
import app.tandemforactual.ui.feature.sync.isBudgetMutationReviewable
import app.tandemforactual.ui.feature.sync.isUncertainWriteOperationNotFound
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.route_change_history
import app.tandemforactual.ui.generated.resources.session_amount_largest
import app.tandemforactual.ui.generated.resources.session_api_actual_only
import app.tandemforactual.ui.generated.resources.session_api_actual_operation_failed
import app.tandemforactual.ui.generated.resources.session_api_actual_unavailable
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_busy
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_failed
import app.tandemforactual.ui.generated.resources.session_api_duplicate_imported_id
import app.tandemforactual.ui.generated.resources.session_api_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_api_invalid_budget_password
import app.tandemforactual.ui.generated.resources.session_api_invalid_credentials
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_api_invalid_request
import app.tandemforactual.ui.generated.resources.session_api_invalid_request_sign_in
import app.tandemforactual.ui.generated.resources.session_api_not_found
import app.tandemforactual.ui.generated.resources.session_api_not_found_sync
import app.tandemforactual.ui.generated.resources.session_api_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_api_operation_not_found
import app.tandemforactual.ui.generated.resources.session_api_operation_rejected
import app.tandemforactual.ui.generated.resources.session_api_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_api_schedule_changed
import app.tandemforactual.ui.generated.resources.session_api_sign_in_required
import app.tandemforactual.ui.generated.resources.session_api_statement_preview_failed
import app.tandemforactual.ui.generated.resources.session_api_status_bad_request
import app.tandemforactual.ui.generated.resources.session_api_status_forbidden
import app.tandemforactual.ui.generated.resources.session_api_status_server_error
import app.tandemforactual.ui.generated.resources.session_api_status_throttled
import app.tandemforactual.ui.generated.resources.session_api_status_unauthorized
import app.tandemforactual.ui.generated.resources.session_api_tandem_not_ready
import app.tandemforactual.ui.generated.resources.session_api_tandem_route_unavailable
import app.tandemforactual.ui.generated.resources.session_budget_action_busy
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_credential_access_failed
import app.tandemforactual.ui.generated.resources.session_credential_expired
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import app.tandemforactual.ui.generated.resources.session_edit_discarded
import app.tandemforactual.ui.generated.resources.session_edit_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_mutation_hidden_category_missing
import app.tandemforactual.ui.generated.resources.session_mutation_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_mutation_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_mutation_operation_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_mutation_reorder_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_unexpected
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import app.tandemforactual.ui.generated.resources.session_pending_device_change_notice
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.session_saved_not_refreshed
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import app.tandemforactual.ui.generated.resources.session_sign_out_still_linked
import app.tandemforactual.ui.generated.resources.session_sync_failed_saved_copy
import app.tandemforactual.ui.generated.resources.session_sync_open_budget_first
import app.tandemforactual.ui.generated.resources.session_transaction_status_unknown
import app.tandemforactual.ui.generated.resources.session_transaction_syncing
import app.tandemforactual.ui.generated.resources.session_transaction_waiting_to_sync
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.session_undo_already_synced
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_try_again
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.transactions_date_before_minimum
import app.tandemforactual.ui.generated.resources.transactions_date_confirm_future
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemMobileSessionTest {
    @Test
    fun scheduleChangesAreSavedLocallyWhileSignedOut() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })

                assertFalse(session.isAuthenticated)
                assertTrue(
                    session.schedules.manageBudgetSchedule(
                        budgetId = "budget-1",
                        scheduleId = "schedule-post",
                        action = "post",
                        name = null,
                        encryptionPassword = null,
                        expectedNextDate = "2026-11-15",
                    ),
                )
                assertTrue(
                    session.schedules.manageBudgetSchedule(
                        budgetId = "budget-1",
                        scheduleId = "schedule-skip",
                        action = "skip",
                        name = null,
                        encryptionPassword = null,
                        expectedNextDate = "2026-11-16",
                    ),
                )
                assertTrue(
                    session.schedules.manageBudgetSchedule(
                        budgetId = "budget-1",
                        scheduleId = "schedule-edit",
                        action = "edit",
                        name = null,
                        encryptionPassword = null,
                        fields = Json.parseToJsonElement("""{"name":"Offline insurance"}""").jsonObject,
                    ),
                )
                assertTrue(
                    session.schedules.manageBudgetSchedule(
                        budgetId = "budget-1",
                        scheduleId = "schedule-delete",
                        action = "delete",
                        name = null,
                        encryptionPassword = null,
                    ),
                )

                val queuedActions = repository.readScheduleActionQueue()
                assertEquals(
                    setOf("schedule-post", "schedule-skip", "schedule-edit", "schedule-delete"),
                    queuedActions.map { it.recordId }.toSet(),
                )
                assertTrue(queuedActions.all { it.status == "queued" })
                assertEquals(setOf("post", "skip", "edit", "delete"), queuedActions.map { it.action }.toSet())
                assertEquals(
                    mapOf("schedule-post" to "2026-11-15", "schedule-skip" to "2026-11-16"),
                    queuedActions.filter { it.action in setOf("post", "skip") }.associate { operation ->
                        operation.recordId to
                            Json
                                .parseToJsonElement(operation.patchJson)
                                .jsonObject["expectedNextDate"]
                                ?.jsonPrimitive
                                ?.content
                    },
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun newPayeeIsSavedAndAvailableFromTheLocalQueueWhileSignedOut() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                assertFalse(session.isAuthenticated)

                val localPayeeId = session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null)

                assertNotNull(localPayeeId)
                assertTrue(localPayeeId.startsWith("local-payee-"))
                assertEquals("Corner Market", session.payeeRecords.single().displayName)
                val queued = repository.readBudgetMutationQueue().items.single()
                val queuedPayee = decodeBudgetReorderQueue(queued.patchJson).moves.single()
                assertEquals(BudgetReorderKind.CREATE_PAYEE, queuedPayee.kind)
                assertEquals(localPayeeId, queuedPayee.itemId)

                val restoredSession = TandemMobileSession(apiClient, database, { 1_000L })
                assertFalse(restoredSession.isAuthenticated)
                assertTrue(restoredSession.budgetQueue.restoreBudgetReorderQueue())
                restoredSession.loadLocalRecords("budget-1")

                assertEquals(localPayeeId, restoredSession.payeeRecords.single().recordId)
                assertEquals("Corner Market", restoredSession.payeeRecords.single().displayName)
            } finally {
                database.close()
            }
        }

    @Test
    fun offBudgetAccountsTakeTransactionsWithoutACategory() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applyFullSnapshot(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    cursor = "cursor-1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "account",
                                recordId = "car",
                                revision = "car-revision-1",
                                bodyJson = """{"id":"car","name":"Honda","offbudget":true}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category",
                                recordId = "category-1",
                                revision = "category-revision-1",
                                bodyJson = """{"id":"category-1","name":"Groceries"}""",
                                generation = "generation-1",
                            ),
                        ),
                )
                preferences.putValue("internal:budget-cache-owner-v1", cacheOwner("http://127.0.0.1:1", "principal-old"))
                val session =
                    TandemMobileSession(
                        TandemApiClient(allowInsecurePrivateNetwork = true),
                        database,
                        { 1_000L },
                        currentDateIso = { "2026-11-12" },
                    )
                session.loadLocalRecords("budget-1")

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "car",
                        payeeId = null,
                        categoryId = "category-removed-after-selection",
                        amountText = "-1500.00",
                        dateText = "2026-11-12",
                        notes = "Balance adjustment",
                        encryptionPassword = null,
                        splitLines = listOf(-75_000L to "category-removed-after-selection", -75_000L to "another-removed-category"),
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val queued = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                assertEquals(-150_000L, queued.optimisticAmountMinor)
                assertTrue(""""category":null""" in queued.patchJson)
                assertTrue(""""category":null""" in queued.optimisticJson.orEmpty())
                assertNull(queued.optimisticCategoryId)
                assertFalse("subtransactions" in queued.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun aNewTransactionLetsRulesChangeItsCategoryOnlyWhenAsked() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applyFullSnapshot(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    cursor = "cursor-1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "account",
                                recordId = "checking",
                                revision = "checking-revision-1",
                                bodyJson = """{"id":"checking","name":"Checking","offbudget":false}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category",
                                recordId = "food",
                                revision = "food-revision-1",
                                bodyJson = """{"id":"food","name":"Food"}""",
                                generation = "generation-1",
                            ),
                        ),
                )
                preferences.putValue("internal:budget-cache-owner-v1", cacheOwner("http://127.0.0.1:1", "principal-old"))
                val session =
                    TandemMobileSession(
                        TandemApiClient(allowInsecurePrivateNetwork = true),
                        database,
                        { 1_000L },
                        currentDateIso = { "2026-11-12" },
                    )
                session.loadLocalRecords("budget-1")

                for ((note, rulesSetCategory) in listOf("kept" to false, "ruled" to true)) {
                    assertTrue(
                        session.transactions.createTransaction(
                            budgetId = "budget-1",
                            accountId = "checking",
                            payeeId = null,
                            categoryId = "food",
                            amountText = "-10.00",
                            dateText = "2026-11-12",
                            notes = note,
                            encryptionPassword = null,
                            rulesSetCategory = rulesSetCategory,
                        ),
                        session.transactionWriteMessage?.toString(),
                    )
                }
                val patches =
                    repository
                        .readPendingWrites("budget-1")
                        .filter { it.recordType == "transaction" }
                        .map { Json.parseToJsonElement(it.patchJson).jsonObject }
                        .associateBy { it.getValue("notes").jsonPrimitive.content }
                assertFalse(RULES_SET_CATEGORY in patches.getValue("kept"))
                assertEquals(JsonPrimitive(true), patches.getValue("ruled")[RULES_SET_CATEGORY])
                assertEquals(JsonPrimitive("food"), patches.getValue("ruled")["category"])
            } finally {
                database.close()
            }
        }

    @Test
    fun queuedSplitCreateCanBeEditedWithoutDroppingItsLines() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applyFullSnapshot(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    cursor = "cursor-1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "account",
                                recordId = "checking",
                                revision = "checking-revision-1",
                                bodyJson = """{"id":"checking","name":"Checking","offbudget":false}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category",
                                recordId = "food",
                                revision = "food-revision-1",
                                bodyJson = """{"id":"food","name":"Food"}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category",
                                recordId = "home",
                                revision = "home-revision-1",
                                bodyJson = """{"id":"home","name":"Home"}""",
                                generation = "generation-1",
                            ),
                        ),
                )
                preferences.putValue("internal:budget-cache-owner-v1", cacheOwner("http://127.0.0.1:1", "principal-old"))
                val session =
                    TandemMobileSession(
                        TandemApiClient(allowInsecurePrivateNetwork = true),
                        database,
                        { 1_000L },
                        currentDateIso = { "2026-11-12" },
                    )
                session.loadLocalRecords("budget-1")

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "checking",
                        payeeId = null,
                        categoryId = null,
                        amountText = "-10.00",
                        dateText = "2026-11-12",
                        notes = "before",
                        encryptionPassword = null,
                        splitLines = listOf(-600L to "food", -400L to "home"),
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val queuedCreate = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }

                assertTrue(
                    session.transactions.updateSplit(
                        "budget-1",
                        SplitEdit(
                            parentId = queuedCreate.recordId,
                            lines = listOf(SplitEditLine(null, -700L, "food"), SplitEditLine(null, -300L, "home")),
                            amountMinor = -1_000L,
                            notes = "after",
                            payeeId = null,
                        ),
                    ),
                    session.transactionWriteMessage?.toString(),
                )

                val updated = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                val body = Json.parseToJsonElement(updated.patchJson).jsonObject
                val lines = body.getValue("subtransactions") as kotlinx.serialization.json.JsonArray
                val amounts =
                    lines.map { line ->
                        val amount = line.jsonObject.getValue("amount")
                        amount.jsonPrimitive.content
                    }
                assertEquals(queuedCreate.operationId, updated.operationId)
                assertEquals("CREATE", updated.action)
                assertEquals(listOf("-700", "-300"), amounts)
                assertEquals("after", body.getValue("notes").jsonPrimitive.content)
            } finally {
                database.close()
            }
        }

    @Test
    fun transactionCanUseOfflinePayeeWhileSignedOut() =
        runBlocking {
            val database = newDatabase()
            val serverUrl = "http://127.0.0.1:1"
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applyFullSnapshot(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    cursor = "cursor-1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "account",
                                recordId = "account-1",
                                revision = "account-revision-1",
                                bodyJson = """{"id":"account-1","name":"Checking","offbudget":false}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category-group",
                                recordId = "group-1",
                                revision = "group-revision-1",
                                bodyJson = """{"id":"group-1","name":"Daily"}""",
                                generation = "generation-1",
                            ),
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "category",
                                recordId = "category-1",
                                revision = "category-revision-1",
                                bodyJson = """{"id":"category-1","name":"Groceries","group":"group-1"}""",
                                generation = "generation-1",
                            ),
                        ),
                )
                preferences.putValue("internal:budget-cache-owner-v1", cacheOwner(serverUrl, "principal-old"))
                val apiClient = TandemApiClient(allowInsecurePrivateNetwork = true)
                val session =
                    TandemMobileSession(
                        apiClient,
                        database,
                        { 1_000L },
                        currentDateIso = { "2026-11-12" },
                    )

                assertFalse(session.isAuthenticated)
                session.loadLocalRecords("budget-1")
                val localPayeeId = session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null)
                assertNotNull(localPayeeId)

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "account-1",
                        payeeId = localPayeeId,
                        categoryId = "category-1",
                        amountText = "12.50",
                        dateText = "2026-11-12",
                        notes = "Groceries",
                        encryptionPassword = null,
                    ),
                )

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "account-1",
                        payeeId = localPayeeId,
                        categoryId = "category-1",
                        amountText = "-0.02",
                        dateText = "2026-11-12",
                        notes = "Spending",
                        encryptionPassword = null,
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val transactions = repository.readPendingWrites("budget-1").filter { it.recordType == "transaction" }
                assertEquals(-2L, transactions.single { it.optimisticAmountMinor != 1250L }.optimisticAmountMinor)
                val queuedTransaction = transactions.single { it.optimisticAmountMinor == 1250L }
                assertEquals("queued", queuedTransaction.status)
                assertEquals(localPayeeId, queuedTransaction.optimisticPayeeId)
                assertEquals(localPayeeId, repository.findRecord("budget-1", "transaction", queuedTransaction.recordId)?.payeeId)
                assertTrue(
                    repository
                        .readBudgetMutationQueue()
                        .items
                        .flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                        .any { it.kind == BudgetReorderKind.CREATE_PAYEE && it.itemId == localPayeeId },
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun removingABudgetWaitsForUnsyncedChangesThenDeletesItsCopy() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.loadLocalRecords("budget-1")

                assertNotNull(session.removeBudgetBlocker("budget-1"))
                assertNotNull(session.removeBudgetFromDevice("budget-1", null))
                assertTrue(repository.hasCachedSnapshot("budget-1"))

                repository.budgetWrites("budget-1").forEach { repository.discardWrite(it.operationId) }
                assertNull(session.removeBudgetBlocker("budget-1"))
                assertNull(session.removeBudgetFromDevice("budget-1", null))
                assertFalse(repository.hasCachedSnapshot("budget-1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun removingABudgetDeletesItsPlanningRecordsAndForgetsTheirKey() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val keyring = session.planning.keyring
                val store =
                    PlanningStore(
                        database.planningRecordDao(),
                        "budget-1",
                        { keyring.cipherFor("budget-1") },
                        { 2026 },
                        UnlockedWriteLock,
                    ) { 1_000L }
                store.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
                assertTrue(database.planningRecordDao().all("budget-1").isNotEmpty())
                assertNotNull(keyring.existingKey("budget-1"))

                assertNull(session.removeBudgetFromDevice("budget-1", null))

                assertTrue(database.planningRecordDao().all("budget-1").isEmpty())
                assertNull(keyring.existingKey("budget-1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun downloadingABudgetAgainKeepsItsUnsentEditsToReplay() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val outbox = database.outboxDao()
                outbox.put(pendingTransactionWrite(status = "uncertain", serverOperationId = "server-1"))
                outbox.put(pendingTransactionWrite(status = "committed").copy(operationId = "done", idempotencyKey = "done-key"))
                val session = TandemMobileSession(TandemApiClient(), database, { 2_000L })
                session.loadLocalRecords("budget-1")

                assertEquals(2, session.downloadBudgetAgain("budget-1", null))
                assertFalse(repository.hasCachedSnapshot("budget-1"))
                val kept = repository.budgetWrites("budget-1")
                assertEquals(setOf("edit-1", "operation-1"), kept.map { it.operationId }.toSet())
                assertTrue(kept.all { it.status == "queued" && it.serverOperationId == null && it.attemptCount == 0 })
            } finally {
                database.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainKeepsItsUnsentEditsInTheNewVault() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            val newVault = newDatabase()
            try {
                val vaultRepository = LocalBudgetRepository(oldVault) { 1_000L }
                seedCachedBudget(vaultRepository, AppPreferencesStore(oldVault), withPendingWrite = true)
                var committed: Set<String>? = null
                var deleted = 0
                val vault =
                    object : EncryptedBudgetVault {
                        override fun hasStore(budgetId: String) = true

                        override suspend fun open(
                            budgetId: String,
                            password: String,
                        ): TandemDatabase? = null

                        override suspend fun create(
                            budgetId: String,
                            password: String,
                        ) = object : PendingEncryptedBudget {
                            override val database = newVault

                            override suspend fun commit() {
                                committed = LocalBudgetRepository(newVault) { 2_000L }.budgetWrites(budgetId).map { it.operationId }.toSet()
                            }

                            override suspend fun discard() = Unit
                        }

                        override fun delete(budgetId: String) {
                            deleted += 1
                        }

                        override fun deleteAll() = Unit
                    }
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.scheduleActionEncryptionPasswords["budget-1"] = "secret"

                assertEquals(1, session.downloadBudgetAgain("budget-1", vault))
                assertEquals(0, deleted, "committing the new vault replaces the old one")
                assertEquals(setOf("edit-1"), committed)
                assertEquals(setOf("budget-1"), session.vaultsWithUnsentEdits())
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainNeverLeavesItsEditsOnlyInMemory() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            val newVault = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = true)
                val vault = RecordingVault(newVault)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.scheduleActionEncryptionPasswords.clear()

                assertNotNull(session.downloadAgainBlocker("budget-1", password = ""))
                assertNull(session.downloadBudgetAgain("budget-1", vault, password = ""))
                assertEquals(0, vault.deleted)
                assertEquals("budget-1", session.boundEncryptedBudgetId)

                assertNull(session.downloadAgainBlocker("budget-1", password = "secret"))
                assertEquals(1, session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted)
                assertEquals(setOf("edit-1"), vault.committed)
                assertNull(session.boundEncryptedBudgetId)
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun aLockedEncryptedBudgetMustBeUnlockedBeforeDownloadingAgain() =
        runBlocking {
            val main = newDatabase()
            try {
                val vault = RecordingVault(main)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.encryptedStorageRequired = setOf("budget-1")

                assertNotNull(session.downloadAgainBlocker("budget-1", password = "secret"))
                assertNull(session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted)
            } finally {
                main.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainKeepsTheOldVaultWhenTheNewOneCantBeMade() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            try {
                val vaultRepository = LocalBudgetRepository(oldVault) { 1_000L }
                seedCachedBudget(vaultRepository, AppPreferencesStore(oldVault), withPendingWrite = true)
                val vault = RecordingVault(main, createFails = true)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)

                assertNull(session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted)
                assertNull(vault.committed)
                assertEquals("budget-1", session.boundEncryptedBudgetId)
                assertTrue(vaultRepository.hasCachedSnapshot("budget-1"))
                assertEquals(listOf("edit-1"), vaultRepository.readPendingWrites("budget-1").map { it.operationId })
                assertEquals(uiText(Res.string.session_download_again_keep_failed), session.syncError)
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetWithNothingUnsentDeletesItsVault() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
                val vault = RecordingVault(main)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.markVaultUnsentEdits("budget-1", unsent = true)

                assertEquals(0, session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(1, vault.deleted)
                assertNull(vault.committed)
                assertTrue(session.vaultsWithUnsentEdits().isEmpty())
            } finally {
                main.close()
                oldVault.close()
            }
        }

    private class RecordingVault(
        private val fresh: TandemDatabase,
        private val createFails: Boolean = false,
    ) : EncryptedBudgetVault {
        var committed: Set<String>? = null
        var deleted = 0

        override fun hasStore(budgetId: String) = true

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            check(!createFails) { "no space left" }
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit() {
                    committed = LocalBudgetRepository(fresh) { 2_000L }.budgetWrites(budgetId).map { it.operationId }.toSet()
                }

                override suspend fun discard() = Unit
            }
        }

        override fun delete(budgetId: String) {
            deleted += 1
        }

        override fun deleteAll() = Unit
    }

    @Test
    fun deletedTransactionsCanBeUndoneUntilTheyAreSent() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.loadLocalRecords("budget-1")

                assertTrue(
                    session.transactions.deleteTransactionsWithUndo("budget-1", setOf("txn-1")),
                    session.transactionWriteMessage?.toString(),
                )
                val notice = assertNotNull(session.transactions.undoNotice)
                assertEquals(pluralUiText(Res.plurals.session_transactions_deleted, 1, "1"), notice.message)
                assertEquals(setOf("txn-1"), notice.transactionIds)
                assertTrue(repository.readPendingWrites("budget-1").any { it.action == "DELETE" && it.status == "queued" })

                session.transactions.undoTransactionDeletes(notice)
                assertNull(session.transactions.undoNotice)
                assertTrue(repository.readPendingWrites("budget-1").none { it.action == "DELETE" && it.status == "queued" })
                assertEquals(listOf("txn-1"), session.transactionRecords.map { it.recordId })

                assertTrue(session.transactions.deleteTransactionsWithUndo("budget-1", setOf("txn-1")))
                val second = assertNotNull(session.transactions.undoNotice)
                repository
                    .readPendingWrites(
                        "budget-1",
                    ).filter { it.status == "queued" }
                    .forEach { repository.discardWrite(it.operationId) }
                session.transactions.undoTransactionDeletes(second)
                val failed = assertNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.session_undo_already_synced), failed.message)
                assertEquals(AppRoute.CHANGE_HISTORY, failed.openRoute)
                assertEquals(uiText(Res.string.route_change_history), undoNoticeActionLabel(failed))
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(second))
                assertEquals(
                    uiText(Res.string.session_undo),
                    undoNoticeActionLabel(UndoNotice(9, "Archived".asUiText(), "budget-1", emptySet(), undo = {})),
                )
                assertNull(undoNoticeActionLabel(UndoNotice(10, "Saved".asUiText(), "budget-1", emptySet())))
                session.transactions.dismissUndoNotice(failed.id)
                assertNull(session.transactions.undoNotice)
            } finally {
                database.close()
            }
        }

    @Test
    fun deletingAnUnsentNewTransactionCanBeUndoneAlongsideSyncedOnes() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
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
                        patchJson = """{"id":"txn-new","amount":-500,"account":"checking"}""",
                        optimisticJson = """{"id":"txn-new","amount":-500,"account":"checking"}""",
                        createdAtEpochMs = 1_000L,
                        optimisticProjection = LocalRecordProjection("2026-11-02", "checking", null, null, -500L, null),
                    ),
                )
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.loadLocalRecords("budget-1")

                assertTrue(session.transactions.deleteTransactionsWithUndo("budget-1", setOf("txn-new", "txn-1")))
                val notice = assertNotNull(session.transactions.undoNotice)
                assertEquals(pluralUiText(Res.plurals.session_transactions_deleted, 2, "2"), notice.message)
                assertEquals(setOf("txn-new", "txn-1"), notice.transactionIds)
                assertTrue(session.transactionRecords.none { it.recordId == "txn-new" })

                session.transactions.undoTransactionDeletes(notice)
                assertNull(session.transactions.undoNotice)
                val writes = repository.readPendingWrites("budget-1")
                assertEquals("queued", writes.single { it.operationId == "create-1" }.status)
                assertTrue(writes.none { it.action == "DELETE" && it.status == "queued" })
                assertEquals(setOf("txn-1", "txn-new"), session.transactionRecords.map { it.recordId }.toSet())
            } finally {
                database.close()
            }
        }

    @Test
    fun blankBudgetIdsAreNeverCachedInsteadOfCrashing() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                assertFalse(session.hasCachedBudgetSnapshot(""))
                assertFalse(session.hasCachedBudgetSnapshot(" budget-1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetMoneyMovesAndTheirUndoGoThroughTheBudgetQueue() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val target = BudgetMonthTarget("budget-1", "2026-11", null)

                val move = MoneyMove.Between("category-1", "category-2", 250)
                assertTrue(session.applyMoneyMove(target, move))
                assertTrue(session.applyMoneyMove(target, move.reversed()))
                val assign = MoneyMove.SetAssigned("category-1", 12_500, 10_000)
                assertTrue(session.applyMoneyMove(target, assign))
                assertEquals(12_500L, session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")["category-1"])
                assertTrue(session.applyMoneyMove(target, assign.reversed()))
                assertEquals(10_000L, session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")["category-1"])
                assertTrue(session.restoreHeldAmount(target, 500))
                assertTrue(session.restoreHeldAmount(target, 0))

                val kinds =
                    repository
                        .readBudgetMutationQueue()
                        .items
                        .flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                        .map { it.kind }
                        .toSet()
                assertEquals(
                    setOf(
                        BudgetReorderKind.MOVE_BUDGET_MONEY,
                        BudgetReorderKind.SET_CATEGORY_AMOUNT,
                        BudgetReorderKind.RESET_BUDGET_HOLD,
                        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
                    ),
                    kinds,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetAccountPayeeAmountAndStatementChangesQueueWhileSignedOut() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                assertFalse(session.isAuthenticated)

                assertTrue(session.budgetEdits.setBudgetCategoryAmount("budget-1", "category-1", "2026-11", 12_500, null))
                assertTrue(session.budgetEdits.setBudgetCategoryCarryover("budget-1", "category-1", "2026-11", true, null))
                assertTrue(session.budgetEdits.copyBudgetMonth("budget-1", "2026-11", null))
                assertTrue(session.budgetEdits.applyBudgetTemplate("budget-1", "2026-11", listOf("category-1" to 9_000), null))
                assertTrue(session.budgetEdits.holdBudgetForNextMonth("budget-1", "2026-11", 500, null))
                assertTrue(session.budgetEdits.resetBudgetHold("budget-1", "2026-11", null))
                assertTrue(session.budgetEdits.moveBudgetMoney("budget-1", "2026-11", "category-1", "category-2", 250, null))
                assertTrue(session.budgetEdits.createBudgetAccount("budget-1", "Travel card", false, null, null))
                assertTrue(session.budgetEdits.closeBudgetAccount("budget-1", "account-1", null, null, null))
                assertTrue(session.budgetEdits.renameBudgetAccount("budget-1", "account-1", "Daily checking", null))
                assertTrue(session.budgetEdits.reopenBudgetAccount("budget-1", "account-1", null))
                assertTrue(session.budgetEdits.setBudgetCategoryNote("budget-1", "category-1", " Weekly shop ", null))
                assertTrue(session.budgetEdits.setBudgetCategoryGroupNote("budget-1", "group-1", "Day to day", null))
                assertTrue(session.budgetEdits.setBudgetAccountNote("budget-1", "account-1", "Joint", null))
                assertTrue(session.budgetEdits.setBudgetMonthNote("budget-1", "2026-11", "Holiday", null, "November 2026"))
                assertTrue(
                    session.budgetEdits.moveBudgetAccount(
                        "budget-1",
                        "account-1",
                        "account-2",
                        null,
                        desiredOrder = listOf("account-2", "account-1"),
                    ),
                )
                assertTrue(session.budgetEdits.manageBudgetPayee("budget-1", "payee-1", "rename", "Corner Market", null, null))
                assertTrue(session.budgetEdits.manageBudgetPayee("budget-1", "payee-1", "merge", null, "payee-2", null))
                assertTrue(session.budgetEdits.manageBudgetPayee("budget-1", "payee-1", "delete", null, null, null))
                assertTrue(session.budgetEdits.manageBudgetPayee("budget-1", "payee-1", "default-category", null, null, null, "category-1"))
                assertTrue(
                    session.budgetEdits.importStatementTransactions(
                        "budget-1",
                        "account-1",
                        listOf(StatementImportItem("2026-11-01", -1_250, "Corner Market", null, "import-1")),
                        null,
                    ),
                )

                val queued = repository.readBudgetMutationQueue().items
                val operations = queued.flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                assertEquals(21, operations.size)
                assertEquals(
                    setOf(
                        BudgetReorderKind.SET_CATEGORY_AMOUNT,
                        BudgetReorderKind.SET_CATEGORY_CARRYOVER,
                        BudgetReorderKind.COPY_BUDGET_MONTH,
                        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
                        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
                        BudgetReorderKind.RESET_BUDGET_HOLD,
                        BudgetReorderKind.MOVE_BUDGET_MONEY,
                        BudgetReorderKind.CREATE_ACCOUNT,
                        BudgetReorderKind.CLOSE_ACCOUNT,
                        BudgetReorderKind.RENAME_ACCOUNT,
                        BudgetReorderKind.REOPEN_ACCOUNT,
                        BudgetReorderKind.MOVE_ACCOUNT,
                        BudgetReorderKind.RENAME_PAYEE,
                        BudgetReorderKind.MERGE_PAYEE,
                        BudgetReorderKind.DELETE_PAYEE,
                        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY,
                        BudgetReorderKind.IMPORT_STATEMENT,
                        BudgetReorderKind.SET_CATEGORY_NOTE,
                        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
                        BudgetReorderKind.SET_ACCOUNT_NOTE,
                        BudgetReorderKind.SET_MONTH_NOTE,
                    ),
                    operations.map { it.kind }.toSet(),
                )
                val notes = session.budgetQueue
                assertEquals("Weekly shop", notes.noteOverridesFor("budget-1", BudgetReorderKind.SET_CATEGORY_NOTE)["category-1"])
                assertEquals("Day to day", notes.noteOverridesFor("budget-1", BudgetReorderKind.SET_CATEGORY_GROUP_NOTE)["group-1"])
                assertEquals("Joint", notes.noteOverridesFor("budget-1", BudgetReorderKind.SET_ACCOUNT_NOTE)["account-1"])
                assertEquals("Holiday", notes.noteOverridesFor("budget-1", BudgetReorderKind.SET_MONTH_NOTE)["2026-11"])
                assertEquals("November 2026", operations.single { it.kind == BudgetReorderKind.SET_MONTH_NOTE }.name)
                assertEquals(null, operations.single { it.kind == BudgetReorderKind.IMPORT_STATEMENT }.name)
                assertTrue(queued.all { it.status == "queued" })
                assertEquals(9_000L, session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")["category-1"])
                assertEquals(
                    "Travel card",
                    session.budgetQueue
                        .accountRecordsWithPendingCreates("budget-1", emptyList())
                        .single()
                        .displayName,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun bankSyncAndStatementPreviewRequireTandemWhenTheServerIsOffline() =
        runBlocking {
            val database = newDatabase()
            val serverUrl = "http://127.0.0.1:1"
            val engine = MockEngine { throw kotlinx.io.IOException("offline") }
            val files =
                object : app.tandemforactual.data.database.ActualBudgetFiles {
                    override fun open(budgetId: String) = null

                    override fun install(
                        budgetId: String,
                        bytes: ByteArray,
                    ) = error("offline")

                    override fun remove(budgetId: String) = Unit

                    override fun snapshot(
                        budgetId: String,
                        write: (path: String) -> Unit,
                    ) = error("offline")

                    override fun retire(
                        budgetId: String,
                        label: String,
                    ) = Unit
                }
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                preferences.putValue("internal:budget-cache-owner-v1", cacheOwner(serverUrl, "principal-old"))
                val credentialStore = memoryCredentialStore(storedSession(serverUrl, "principal-old"))
                val session =
                    TandemMobileSession(
                        TandemApiClient(allowInsecurePrivateNetwork = true, http = HttpClient(engine), budgetFiles = files),
                        database,
                        { 1_000L },
                        credentialStore,
                    )
                assertEquals(serverUrl, session.restoreStoredSession())
                session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.BUDGET, 1))

                assertFalse(session.banking.runBankSync("budget-1", null))

                assertFalse(session.isServerReachable)
                assertEquals(
                    uiText(Res.string.session_api_address_unreachable),
                    session.budgetActionMessage,
                )
                assertEquals(uiText(Res.string.sync_try_again), session.feedback.budgetActionMessageActionLabel)

                assertTrue(
                    runCatching {
                        session.budgetEdits.statementLedger("budget-1", "account-1", "2026-11-01", "2026-11-30", null)
                    }.exceptionOrNull() is TandemApiException,
                )
                assertFalse(session.isServerReachable)
                assertTrue(repository.readBudgetMutationQueue().items.isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun openIdVerifierSurvivesBackgroundTimeButIsBoundToServerAndExpires() {
        var now = 1_000L
        val state = OpenIdLoginProofState { now }
        val requestProof = state.begin("https://tandem.example")

        assertEquals(43, requestProof.codeChallenge.length)
        assertEquals(43, requestProof.callbackState.length)
        assertNull(state.takeVerifierForCallback("https://tandem.example", "X".repeat(43)))
        assertNotNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))

        now += 60_000L
        val nextProof = state.begin("https://tandem.example")
        assertNull(state.takeVerifierForCallback("https://other.example", nextProof.callbackState))
        assertNull(state.takeVerifierForCallback("https://tandem.example", nextProof.callbackState))

        val expiringProof = state.begin("https://tandem.example")
        now += OPEN_ID_PROOF_TTL_MILLIS
        assertNull(state.takeVerifierForCallback("https://tandem.example", expiringProof.callbackState))
    }

    @Test
    fun openIdTransientVerifierRestoresForCompletionThenExpiresOnRestore() {
        var now = 1_000L
        val original = OpenIdLoginProofState { now }
        val requestProof = original.begin("https://tandem.example")
        val snapshot = original.saveTransientSnapshot()

        val restored = OpenIdLoginProofState.restoreTransientSnapshot(snapshot, { now })
        assertNotNull(restored.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertNull(restored.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))

        now += OPEN_ID_PROOF_TTL_MILLIS
        val expired = OpenIdLoginProofState.restoreTransientSnapshot(snapshot, { now })
        assertNull(expired.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        val overlong =
            OpenIdLoginProofState.restoreTransientSnapshot(
                listOf("verifier", "https://tandem.example", requestProof.callbackState, (now + OPEN_ID_PROOF_TTL_MILLIS * 2).toString()),
                { now },
            )
        assertNull(overlong.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        original.clear()
        assertNull(original.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertEquals(listOf("", "", "", "0"), original.saveTransientSnapshot())
    }

    @Test
    fun cancellingOpenIdSignInClearsTheTransientVerifier() {
        val now = 1_000L
        val state = OpenIdLoginProofState { now }
        val requestProof = state.begin("https://tandem.example")
        val session = TandemMobileSession(TandemApiClient(), null, { now }, openIdLoginProofState = state)

        session.cancelActualOpenIdSignIn()

        assertNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertEquals(listOf("", "", "", "0"), state.saveTransientSnapshot())
    }

    @Test
    fun acceptsOnlyShortLivedTandemOpenIdReturnsWithMatchingState() {
        val token = "4f0c6a1e-2b1d-4c51-9d4e-1a2b3c4d5e6f"
        val callbackState = "S".repeat(43)
        val base = "app.tandemforactual://signin/complete"
        assertEquals(ActualOpenIdReturn(token, callbackState), actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("https://tandem.example/signin/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("app.tandemforactual:/signin/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("app.tandemforactual://other/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("$base/short/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=x"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token&token=$token"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token#fragment"))
        assertNull(actualOpenIdReturn("$base?code=${"C".repeat(43)}&state=$callbackState"))
    }

    @Test
    fun mapsServerStatusesToAppMessagesWithoutShowingServerText() {
        assertEquals(
            uiText(Res.string.session_api_status_server_error),
            TandemApiException("database trace: private detail", httpStatus = 503).userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            uiText(Res.string.session_api_status_bad_request),
            TandemApiException("raw validation detail", httpStatus = 422).userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            "fallback".asUiText(),
            TandemApiException("raw transport detail").userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            uiText(Res.string.session_api_duplicate_imported_id),
            TandemApiException("duplicate_imported_id", httpStatus = 400, safeMessageOverride = "untrusted server text")
                .userFacingMessage("fallback".asUiText()),
        )
    }

    @Test
    fun commonApiErrorsExplainWhatHappenedAndGiveOneNextStep() {
        val messages =
            listOf(
                "actual_only" to
                    (null to uiText(Res.string.session_api_actual_only)),
                "address_unreachable" to (null to uiText(Res.string.session_api_address_unreachable)),
                "actual_unavailable" to (null to uiText(Res.string.session_api_actual_unavailable)),
                "tandem_not_ready" to (null to uiText(Res.string.session_api_tandem_not_ready)),
                "tandem_route_unavailable" to
                    (null to uiText(Res.string.session_api_tandem_route_unavailable)),
                "sign_in_required" to (null to uiText(Res.string.session_api_sign_in_required)),
                "invalid_credentials" to (null to uiText(Res.string.session_api_invalid_credentials)),
                "invalid_budget_password" to (null to uiText(Res.string.session_api_invalid_budget_password)),
                "invalid_device_credential" to (null to uiText(Res.string.session_api_invalid_device_credential)),
                "sign_in_expired" to (null to uiText(Res.string.session_api_invalid_device_credential)),
                "bank_sync_failed" to (null to uiText(Res.string.session_api_bank_sync_failed)),
                "bank_sync_busy" to (null to uiText(Res.string.session_api_bank_sync_busy)),
                "duplicate_imported_id" to (null to uiText(Res.string.session_api_duplicate_imported_id)),
                "statement_preview_failed" to
                    (null to uiText(Res.string.session_api_statement_preview_failed)),
                "actual_operation_failed" to (null to uiText(Res.string.session_api_actual_operation_failed)),
                "operation_uncertain" to
                    (null to uiText(Res.string.session_api_operation_uncertain)),
                "operation_in_progress" to (null to uiText(Res.string.session_api_operation_in_progress)),
                "schedule_changed" to (409 to uiText(Res.string.session_api_schedule_changed)),
                "operation_rejected" to (null to uiText(Res.string.session_api_operation_rejected)),
                "idempotency_key_reused" to
                    (null to uiText(Res.string.session_api_idempotency_key_reused)),
                "operation_result_unavailable" to
                    (null to uiText(Res.string.session_saved_not_refreshed)),
                "invalid_request" to (null to uiText(Res.string.session_api_invalid_request)),
                "server-error" to (503 to uiText(Res.string.session_api_status_server_error)),
            )

        messages.forEach { (code, expected) ->
            assertEquals(expected.second, budgetApiErrorMessage(code, expected.first, "fallback".asUiText()), code)
        }
    }

    @Test
    fun signInAndSyncShareOutageMessagesAndOnlyNamePasswordsForCredentialFailures() {
        val fallback = "fallback".asUiText()
        val sharedOutages =
            listOf(
                "network-error" to (null to uiText(Res.string.session_api_address_unreachable)),
                "http-404" to (404 to uiText(Res.string.session_api_tandem_route_unavailable)),
                "http-405" to (405 to uiText(Res.string.session_api_tandem_route_unavailable)),
                "http-400" to (400 to uiText(Res.string.session_api_status_bad_request)),
                "http-422" to (422 to uiText(Res.string.session_api_status_bad_request)),
                "http-408" to (408 to uiText(Res.string.session_api_status_throttled)),
                "http-429" to (429 to uiText(Res.string.session_api_status_throttled)),
                "http-500" to (500 to uiText(Res.string.session_api_status_server_error)),
                "http-502" to (502 to uiText(Res.string.session_api_status_server_error)),
                "http-503" to (503 to uiText(Res.string.session_api_status_server_error)),
                "http-504" to (504 to uiText(Res.string.session_api_status_server_error)),
                "actual_unavailable" to (503 to uiText(Res.string.session_api_actual_unavailable)),
            )

        sharedOutages.forEach { (code, expected) ->
            val signIn = apiFailureMessage(code, expected.first, ApiFailureContext.SIGN_IN, fallback)
            val sync = apiFailureMessage(code, expected.first, ApiFailureContext.SYNC, fallback)
            assertEquals(expected.second, signIn, "sign-in: $code")
            assertEquals(signIn, sync, "sync: $code")
        }
        assertEquals(
            uiText(Res.string.session_api_status_server_error),
            apiFailureMessage("http-503", null, ApiFailureContext.SYNC, fallback),
        )

        val thrownNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(fallback, ApiFailureContext.SIGN_IN)
        assertEquals(uiText(Res.string.session_api_address_unreachable), thrownNetwork)
        val thrownSyncNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(fallback, ApiFailureContext.SYNC)
        assertEquals(thrownNetwork, thrownSyncNetwork)

        listOf(ApiFailureContext.SIGN_IN, ApiFailureContext.SYNC).forEach { context ->
            assertEquals(uiText(Res.string.session_api_status_unauthorized), apiFailureMessage("http-401", 401, context, fallback))
            assertEquals(uiText(Res.string.session_api_status_forbidden), apiFailureMessage("http-403", 403, context, fallback))
        }

        assertEquals(
            uiText(Res.string.session_api_not_found_sync),
            apiFailureMessage("not_found", 404, ApiFailureContext.SYNC, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_not_found),
            apiFailureMessage("not_found", 404, ApiFailureContext.GENERAL, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_operation_not_found),
            apiFailureMessage("operation_not_found", 404, ApiFailureContext.SYNC, fallback),
        )
        assertFalse(TandemApiException("http-404", 404).indicatesTandemReachable())
        assertTrue(TandemApiException("not_found", 404).indicatesTandemReachable())
        assertFalse(BudgetSyncRemoteException("http-404", 404).indicatesTandemReachable())
        assertTrue(BudgetSyncRemoteException("not_found", 404).indicatesTandemReachable())

        assertEquals(
            uiText(Res.string.session_api_invalid_credentials),
            apiFailureMessage("invalid_credentials", 401, ApiFailureContext.SIGN_IN, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_budget_password),
            apiFailureMessage("invalid_budget_password", 422, ApiFailureContext.SYNC, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_request_sign_in),
            apiFailureMessage("invalid_request", 400, ApiFailureContext.SIGN_IN, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_status_bad_request),
            apiFailureMessage("http-422", 422, ApiFailureContext.SYNC, fallback),
        )
    }

    @Test
    fun mapsEveryBudgetMutationConflictCodeToItsRecoveryActionAndMessage() {
        val cases =
            mapOf(
                "operation_in_progress" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS to
                            uiText(Res.string.session_mutation_operation_in_progress)
                    ),
                "operation_uncertain" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_UNCERTAIN to
                            uiText(Res.string.session_mutation_operation_uncertain)
                    ),
                "operation_rejected" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_REJECTED to
                            uiText(Res.string.session_mutation_operation_rejected)
                    ),
                "idempotency_key_reused" to
                    (
                        BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED to
                            uiText(Res.string.session_mutation_idempotency_key_reused)
                    ),
                "operation_result_unavailable" to
                    (
                        BudgetMutationFailureDisposition.RESULT_UNAVAILABLE to
                            uiText(Res.string.session_saved_not_refreshed)
                    ),
            )

        cases.forEach { (code, expected) ->
            assertEquals(expected.first, budgetMutationFailureDisposition(code), code)
            assertEquals(expected.second, budgetMutationFailureMessage(code), code)
        }
        assertEquals(
            cases.size,
            cases.values
                .map { it.first }
                .distinct()
                .size,
        )
        val recoveryActions =
            mapOf(
                "operation_in_progress" to (true to false),
                "operation_uncertain" to (false to true),
                "operation_rejected" to (true to false),
                "idempotency_key_reused" to (true to false),
                "operation_result_unavailable" to (false to false),
            )
        recoveryActions.forEach { (code, expected) ->
            assertEquals(expected.first, budgetMutationCanRetry(code), "$code can retry")
            assertEquals(expected.second, budgetMutationRequiresActualCheck(code), "$code requires an Actual check")
        }
        assertTrue(budgetMutationRetryNeedsNewKey("operation_rejected"))
        assertTrue(budgetMutationRetryNeedsNewKey("idempotency_key_reused"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_in_progress"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_uncertain"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_result_unavailable"))
        assertTrue(budgetMutationNeedsRefresh("operation_result_unavailable"))
        assertFalse(budgetMutationNeedsRefresh("operation_uncertain"))
        assertEquals(BudgetMutationFailureDisposition.SEND_INTERRUPTED, budgetMutationFailureDisposition(SEND_INTERRUPTED_ERROR_CODE))
        assertTrue(budgetMutationCanRetry(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationRequiresActualCheck(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationRetryNeedsNewKey(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationNeedsRefresh(SEND_INTERRUPTED_ERROR_CODE))
        assertEquals(BudgetMutationFailureDisposition.INPUT_REJECTED, budgetMutationFailureDisposition("invalid_request"))
        assertTrue(budgetMutationCanRetry("invalid_request"))
        assertTrue(budgetMutationRetryNeedsNewKey("invalid_request"))
        assertFalse(budgetMutationRequiresActualCheck("invalid_request"))
        assertEquals(
            uiText(Res.string.session_mutation_hidden_category_missing, "Beauty".asUiText()),
            budgetMutationFailureMessage("invalid_request", BudgetReorderKind.SET_CATEGORY_AMOUNT, "Beauty"),
        )
        val orderKinds =
            listOf(
                BudgetReorderKind.CATEGORY,
                BudgetReorderKind.CATEGORY_GROUP,
                BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
                BudgetReorderKind.MOVE_ACCOUNT,
            )
        orderKinds.forEach { kind ->
            assertTrue(isRejectedBudgetOrderRequest("invalid_request", kind), "$kind needs server update guidance")
            assertEquals(
                uiText(Res.string.session_mutation_reorder_rejected, "Jewelry".asUiText()),
                budgetMutationFailureMessage("invalid_request", kind, "Jewelry"),
                kind.name,
            )
        }
        assertFalse(isRejectedBudgetOrderRequest("invalid_request", BudgetReorderKind.RENAME_CATEGORY))
        assertFalse(isRejectedBudgetOrderRequest("operation_rejected", BudgetReorderKind.CATEGORY))
    }

    @Test
    fun budgetMutationRetryUsesFreshKeysOnlyForTerminalRequestsAndBlocksUnknownOutcomes() {
        val request =
            QueuedBudgetReorder(
                budgetId = "budget-1",
                scopeId = "group-1",
                kind = BudgetReorderKind.RENAME_CATEGORY,
                itemId = "category-1",
                targetId = null,
                desiredOrder = emptyList(),
                encryptionPassword = null,
                name = "Household",
                operationId = "original-key",
            )

        assertEquals(
            request,
            budgetMutationRequestForRetry(request, "operation_in_progress", "replacement-key"),
        )
        assertNull(budgetMutationRequestForRetry(request, "operation_uncertain", "replacement-key"))
        listOf("operation_rejected", "idempotency_key_reused").forEach { code ->
            val retry = budgetMutationRequestForRetry(request, code, "replacement-key")
            assertEquals("replacement-key", retry?.operationId, code)
            assertEquals(request.copy(operationId = "replacement-key"), retry, code)
            assertTrue(budgetMutationRetryNeedsNewKey(code), code)
        }
        listOf("operation_uncertain", "operation_result_unavailable", "unexpected_409", null).forEach { code ->
            assertNull(budgetMutationRequestForRetry(request, code, "replacement-key"), "$code must not be replayed")
            assertFalse(budgetMutationCanRetry(code), "$code must not offer a retry")
            assertFalse(budgetMutationRetryNeedsNewKey(code), "$code must not mint a retry key")
        }
        assertTrue(budgetMutationCanRetry("operation_in_progress"))
        assertTrue(budgetMutationRequiresActualCheck("operation_uncertain"))
        assertFalse(budgetMutationRequiresActualCheck("operation_in_progress"))
        assertEquals(uiText(Res.string.session_mutation_unexpected), budgetMutationFailureMessage("unexpected_409"))
    }

    @Test
    fun budgetMutationReviewUsesTheSharedUserFacingStatusNames() {
        assertEquals(Res.string.sync_needs_review, budgetMutationStatusLabel("conflict"))
        assertEquals(Res.string.sync_uncertain_heading_unknown, budgetMutationStatusLabel("uncertain"))
        assertEquals(Res.string.sync_rejected_title, budgetMutationStatusLabel("rejected"))
        assertEquals(Res.string.sync_uncertain_heading_queued, budgetMutationStatusLabel("queued"))
    }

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
                val rejectedRename =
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
                val laterChange =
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
                    "{\"id\":\"txn-1\",\"amount\":1100,\"account\":\"checking\"}",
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

            assertFalse(
                session.transactions.createTransaction(
                    "budget-1",
                    "account-1",
                    null,
                    null,
                    "1.00",
                    "1990-01-01",
                    "note",
                    null,
                ),
            )
            assertEquals(
                uiText(Res.string.transactions_date_before_minimum, displayTransactionDate("1995-01-01")),
                session.transactionWriteMessage,
            )

            assertFalse(
                session.transactions.updateTransaction(
                    budgetId = "budget-1",
                    transactionId = "transaction-1",
                    amountText = "1.00",
                    notes = "note",
                    originalAmountMinor = -100,
                    transactionType = "Spending",
                    accountId = "account-1",
                    date = "1990-01-01",
                    updateDetails = true,
                ),
            )
            assertEquals(
                uiText(Res.string.transactions_date_before_minimum, displayTransactionDate("1995-01-01")),
                session.transactionWriteMessage,
            )

            for (futureDate in listOf("2036-11-11", "2062-03-04")) {
                for (create in listOf(true, false)) {
                    if (create) {
                        assertFalse(
                            session.transactions.createTransaction(
                                "budget-1",
                                "account-1",
                                null,
                                null,
                                "1.00",
                                futureDate,
                                "note",
                                null,
                            ),
                        )
                    } else {
                        assertFalse(
                            session.transactions.updateTransaction(
                                budgetId = "budget-1",
                                transactionId = "transaction-1",
                                amountText = "1.00",
                                notes = "note",
                                originalAmountMinor = -100,
                                transactionType = "Spending",
                                accountId = "account-1",
                                date = futureDate,
                                updateDetails = true,
                            ),
                        )
                    }
                    assertEquals(uiText(Res.string.transactions_date_confirm_future), session.transactionWriteMessage)
                }
            }

            assertFalse(
                session.transactions.createTransaction(
                    "budget-1",
                    "account-1",
                    null,
                    null,
                    "1.00",
                    "2036-11-11",
                    "note",
                    null,
                    confirmedFutureDate = "2036-11-11",
                ),
            )
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(
                session.transactions.updateTransaction(
                    budgetId = "budget-1",
                    transactionId = "transaction-1",
                    amountText = "1.00",
                    notes = "note",
                    originalAmountMinor = -100,
                    transactionType = "Spending",
                    accountId = "account-1",
                    date = "2027-11-11",
                    updateDetails = true,
                    confirmedFutureDate = "2027-11-11",
                ),
            )
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(
                session.transactions.createTransaction(
                    "budget-1",
                    "account-1",
                    null,
                    null,
                    "1.00",
                    "2062-03-04",
                    "note",
                    null,
                    confirmedFutureDate = "2062-03-04",
                ),
            )
            assertEquals(uiText(Res.string.session_budget_data_unavailable), session.transactionWriteMessage)

            assertFalse(
                session.transactions.updateTransaction(
                    budgetId = "budget-1",
                    transactionId = "transaction-1",
                    amountText = "1.00",
                    notes = "note",
                    originalAmountMinor = -100,
                    transactionType = "Spending",
                    accountId = "account-1",
                    date = "2062-03-04",
                    updateDetails = true,
                    confirmedFutureDate = "2062-03-04",
                ),
            )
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

    @Test
    fun retryKeepsSyncAttentionVisibleUntilSuccess() {
        val previousFailure = SyncPresentationState().failed("Could not sync this budget.".asUiText())

        val retrying = previousFailure.begin()

        assertTrue(retrying.isSyncing)
        assertEquals("Could not sync this budget.".asUiText(), retrying.error)
        assertEquals(SyncPresentationState(), retrying.succeeded())
    }

    @Test
    fun stoppingACancelledRetryKeepsThePreviousSyncAttention() {
        val previousFailure = SyncPresentationState().failed("Could not sync this budget.".asUiText())

        val stopped = previousFailure.begin().stopped()

        assertFalse(stopped.isSyncing)
        assertEquals(previousFailure.error, stopped.error)
    }

    @Test
    fun restoringStoredDeviceSessionDoesNotWaitForTheRemoteBudgetCatalog() =
        runBlocking {
            val savedSession =
                """{"serverUrl":"https://budget.example.test","token":"saved-token","deviceId":"device-1","principalId":"person-1","budgetIds":["budget-1"]}"""
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String = savedSession

                    override fun write(value: String) = Unit

                    override fun clear() = Unit
                }
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            assertEquals("https://budget.example.test", session.restoreStoredSession())
            assertTrue(session.isAuthenticated)
            assertTrue(session.budgets.isEmpty())
            assertFalse(session.budgetCatalogLoaded)
        }

    @Test
    fun transientCredentialReadFailureKeepsStoredCredentialAndCanBeRetried() =
        runBlocking {
            var readAttempts = 0
            var clearCalls = 0
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String? {
                        readAttempts += 1
                        if (readAttempts == 1) error("Keychain is temporarily unavailable")
                        return null
                    }

                    override fun write(value: String) = Unit

                    override fun clear() {
                        clearCalls += 1
                    }
                }
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            assertNull(session.restoreStoredSession())
            assertEquals(0, clearCalls)
            assertFalse(session.isCredentialStored)
            assertEquals(uiText(Res.string.session_credential_access_failed), session.credentialStorageError)

            assertNull(session.restoreStoredSession())
            assertEquals(2, readAttempts)
            assertEquals(0, clearCalls)
            assertNull(session.credentialStorageError)
        }

    @Test
    fun forgettingThisDeviceLocallyClearsTheSessionAndSavedCredential() =
        runBlocking {
            val savedSession =
                """{"serverUrl":"https://budget.example.test","token":"saved-token","deviceId":"device-1","principalId":"person-1","budgetIds":["budget-1"]}"""
            var clearCalls = 0
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String = savedSession

                    override fun write(value: String) = Unit

                    override fun clear() {
                        clearCalls += 1
                    }
                }
            val apiClient = TandemApiClient()
            val session =
                TandemMobileSession(
                    apiClient = apiClient,
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            session.restoreStoredSession()
            assertTrue(session.authenticatedDevice != null)
            assertTrue(apiClient.isAuthenticated)
            assertTrue(session.isCredentialStored)

            session.forgetDeviceLocally()

            assertNull(session.authenticatedDevice)
            assertFalse(apiClient.isAuthenticated)
            assertNull(apiClient.currentServerUrl)
            assertFalse(session.isCredentialStored)
            assertNull(session.deviceRevocationError)
            assertEquals(1, clearCalls)
        }

    @Test
    fun changingPrincipalWithUnresolvedWritesRestoresThePreviousIdentity() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val credentialStore = memoryCredentialStore(oldSession)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, credentialStore)

                session.restoreStoredSession()
                val newDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://old.example.test", apiClient.currentServerUrl)
                assertEquals("principal-old", session.authenticatedDevice?.principalId)
                assertEquals(listOf("budget-1"), session.loadCachedBudgets().map { it.budgetId })
                assertTrue(repository.hasUnresolvedWrites())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(uiText(Res.string.session_sign_in_pending_other_account), session.signInError)
            } finally {
                database.close()
            }
        }

    @Test
    fun changingIdentityChecksTheMainStorageWhileAnEncryptedBudgetIsOpen() =
        runBlocking {
            val database = newDatabase()
            val vault = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                session.restoreStoredSession()
                session.bindEncryptedBudgetDatabase("budget-2", vault)
                val newDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))
                assertTrue(repository.hasUnresolvedWrites())

                repository.clearAllLocalData()
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                assertTrue(session.acceptAuthenticatedIdentity(newDevice, oldSession))
                assertTrue(repository.findCachedBudgetIds().isEmpty())
            } finally {
                database.close()
                vault.close()
            }
        }

    @Test
    fun changingServerWithTheSamePrincipalIsRejectedWhileWritesRemain() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                session.restoreStoredSession()
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-old"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://old.example.test", apiClient.currentServerUrl)
                assertEquals("principal-old", session.authenticatedDevice?.principalId)
                assertTrue(repository.hasUnresolvedWrites())
            } finally {
                database.close()
            }
        }

    @Test
    fun signingInAgainClearsTheEarlierSignInFailureButNotOtherSyncErrors() =
        runBlocking {
            val database = newDatabase()
            try {
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val device = apiClient.restoreStoredSession(storedSession("https://budget.example.test", "principal-1"))
                session.syncPresentation = SyncPresentationState().failed("Sign in again.".asUiText(), "sign_in_expired", 401)
                session.credentialStorageError = uiText(Res.string.session_credential_expired)

                assertTrue(session.acceptAuthenticatedIdentity(device, null))

                assertNull(session.syncError)
                assertEquals(SyncRecovery.RETRY, session.syncRecovery)
                assertNull(session.credentialStorageError)
                session.syncPresentation = SyncPresentationState().failed("Actual is unreachable.".asUiText(), "network-error")
                session.clearSignInFailures()
                assertEquals("Actual is unreachable.".asUiText(), session.syncError)
            } finally {
                database.close()
            }
        }

    @Test
    fun changingIdentityWithoutUnresolvedWritesClearsThePreviousCacheBeforeAdopting() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val oldSession = storedSession("https://old.example.test", "principal-old")
                apiClient.restoreStoredSession(oldSession)
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertTrue(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://new.example.test", apiClient.currentServerUrl)
                assertEquals("principal-new", session.authenticatedDevice?.principalId)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(emptyList(), session.loadCachedBudgets())
                assertEquals(
                    """{"serverUrl":"https://new.example.test","principalId":"principal-new"}""",
                    preferences.read()["internal:budget-cache-owner-v1"],
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun restoringSavedIdentityAdoptsLegacyCacheOwnerWithoutLosingQueuedWrites() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true, saveOwner = false)
                val credential = storedSession("https://old.example.test", "principal-old")
                val session =
                    TandemMobileSession(
                        TandemApiClient(),
                        database,
                        { 1_000L },
                        memoryCredentialStore(credential),
                    )

                assertEquals("https://old.example.test", session.restoreStoredSession())

                assertTrue(repository.hasUnresolvedWrites())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(listOf("budget-1"), session.cachedBudgets.map { it.budgetId })
                assertEquals(
                    cacheOwner("https://old.example.test", "principal-old"),
                    preferences.read()["internal:budget-cache-owner-v1"],
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun interactiveSignInCannotClaimUnknownCacheWhileWritesRemain() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true, saveOwner = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, previousSession = null))

                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.hasUnresolvedWrites())
                assertNull(preferences.read()["internal:budget-cache-owner-v1"])
            } finally {
                database.close()
            }
        }

    @Test
    fun cachedBudgetReadsAreHiddenWhenAuthenticatedIdentityDoesNotOwnTheCache() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val restoredDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-old"))
                session.acceptAuthenticatedIdentity(restoredDevice, null)
                preferences.putValue(
                    "internal:budget-cache-owner-v1",
                    cacheOwner("https://new.example.test", "principal-new"),
                )

                assertTrue(session.loadCachedBudgets().isEmpty())
                session.loadLocalRecords("budget-1")

                assertFalse(session.hasCachedSnapshot)
                assertTrue(session.transactionRecords.isEmpty())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                Unit
            } finally {
                database.close()
            }
        }

    @Test
    fun splitEditsAreBlockedWhenAuthenticatedIdentityDoesNotOwnTheCache() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(
                    repository,
                    preferences,
                    withPendingWrite = false,
                    transactionBodyJson =
                        """{"id":"txn-1","amount":-1000,"account":"checking","isParent":true,"subtransactions":[{"id":"child-1","amount":-500,"category":"food"},{"id":"child-2","amount":-500,"category":"home"}]}""",
                )
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val restoredDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-old"))
                session.acceptAuthenticatedIdentity(restoredDevice, null)
                preferences.putValue(
                    "internal:budget-cache-owner-v1",
                    cacheOwner("https://new.example.test", "principal-new"),
                )

                assertFalse(
                    session.transactions.updateSplit(
                        "budget-1",
                        SplitEdit(
                            parentId = "txn-1",
                            lines =
                                listOf(
                                    SplitEditLine("child-1", -500L, "food"),
                                    SplitEditLine("child-2", -500L, "home"),
                                ),
                            amountMinor = -1_000L,
                            notes = "",
                            payeeId = null,
                        ),
                    ),
                )
                assertEquals(
                    uiText(Res.string.session_edit_transaction_wrong_account),
                    session.transactionWriteMessage,
                )
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun forgettingLocallyKeepsUnresolvedRowsAndExplainsTheyStayOnDevice() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val credentialStore = memoryCredentialStore(storedSession("https://old.example.test", "principal-old"))
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, credentialStore)
                session.restoreStoredSession()

                session.forgetDeviceLocally()

                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.hasUnresolvedWrites())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(uiText(Res.string.session_pending_device_change_notice), pendingDeviceChangeNotice())
            } finally {
                database.close()
            }
        }

    @Test
    fun signingOutRevokesTheServerDeviceBeforeClearingLocalData() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                var savedCredential: String? = storedSession("https://old.example.test", "principal-old")
                val credentialStore =
                    object : DeviceCredentialStore {
                        override fun read(): String? = savedCredential

                        override fun write(value: String) {
                            savedCredential = value
                        }

                        override fun clear() {
                            savedCredential = null
                        }
                    }
                var revokeCalls = 0
                val apiClient = TandemApiClient()
                val session =
                    TandemMobileSession(
                        apiClient,
                        database,
                        { 1_000L },
                        credentialStore,
                        revokeCurrentDeviceForSignOut = {
                            revokeCalls += 1
                            assertNotNull(savedCredential)
                            assertTrue(repository.findCachedBudgetIds().isNotEmpty())
                        },
                    )
                session.restoreStoredSession()

                assertTrue(session.signOutAndClearLocalData())

                assertEquals(1, revokeCalls)
                assertNull(savedCredential)
                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertEquals("", preferences.read()["internal:budget-cache-owner-v1"])
                assertNull(session.signOutNotice)
            } finally {
                database.close()
            }
        }

    @Test
    fun signingOutOfflineClearsLocalDataAndExplainsHowToRevokeTheServerDevice() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                var savedCredential: String? = storedSession("https://old.example.test", "principal-old")
                val credentialStore =
                    object : DeviceCredentialStore {
                        override fun read(): String? = savedCredential

                        override fun write(value: String) {
                            savedCredential = value
                        }

                        override fun clear() {
                            savedCredential = null
                        }
                    }
                val apiClient = TandemApiClient()
                val session =
                    TandemMobileSession(
                        apiClient,
                        database,
                        { 1_000L },
                        credentialStore,
                        revokeCurrentDeviceForSignOut = { throw TandemApiException("network-error") },
                    )
                session.restoreStoredSession()

                assertTrue(session.signOutAndClearLocalData())

                assertNull(savedCredential)
                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertTrue(session.cachedBudgets.isEmpty())
                assertEquals(uiText(Res.string.session_sign_out_still_linked), session.signOutNotice)
            } finally {
                database.close()
            }
        }

    private fun newDatabase(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private suspend fun seedCachedBudget(
        repository: LocalBudgetRepository,
        preferences: AppPreferencesStore,
        withPendingWrite: Boolean,
        saveOwner: Boolean = true,
        transactionBodyJson: String = """{"id":"txn-1","amount":1000,"account":"checking"}""",
    ) {
        repository.applyFullSnapshot(
            budgetId = "budget-1",
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    RemoteBudgetRecord(
                        budgetId = "budget-1",
                        recordType = "transaction",
                        recordId = "txn-1",
                        revision = "revision-1",
                        bodyJson = transactionBodyJson,
                        generation = "generation-1",
                    ),
                ),
        )
        if (saveOwner) {
            preferences.putValue("internal:budget-cache-owner-v1", cacheOwner("https://old.example.test", "principal-old"))
        }
        if (withPendingWrite) {
            repository.enqueueWrite(
                LocalWriteRequest(
                    operationId = "edit-1",
                    idempotencyKey = "edit-key-1",
                    budgetId = "budget-1",
                    recordType = "transaction",
                    recordId = "txn-1",
                    action = LocalWriteAction.UPDATE,
                    baseRevision = "revision-1",
                    baseSnapshotJson = """{"id":"txn-1","amount":1000,"account":"checking"}""",
                    patchJson = """{"amount":1100}""",
                    optimisticJson = """{"id":"txn-1","amount":1100,"account":"checking"}""",
                    createdAtEpochMs = 1_000L,
                    optimisticProjection =
                        LocalRecordProjection(
                            recordDate = "2026-11-01",
                            accountId = "checking",
                            categoryId = null,
                            payeeId = null,
                            amountMinor = 1100L,
                            budgetMonth = null,
                        ),
                ),
            )
        }
    }

    private fun memoryCredentialStore(initial: String) =
        object : DeviceCredentialStore {
            private var value: String? = initial

            override fun read(): String? = value

            override fun write(value: String) {
                this.value = value
            }

            override fun clear() {
                value = null
            }
        }

    private fun storedSession(
        serverUrl: String,
        principalId: String,
    ): String =
        """{"serverUrl":"$serverUrl","token":"saved-token","deviceId":"device-1","principalId":"$principalId","budgetIds":["budget-1"]}"""

    private fun cacheOwner(
        serverUrl: String,
        principalId: String,
    ): String = """{"serverUrl":"$serverUrl","principalId":"$principalId"}"""

    private fun activityTransaction(
        id: String,
        date: String,
        amountMinor: Long,
    ) = BudgetRecordEntity(
        budgetId = "budget-1",
        recordType = "transaction",
        recordId = id,
        remoteJson = "{}",
        remoteRevision = "1",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "generation-1",
        recordDate = date,
        accountId = "account-1",
        categoryId = null,
        payeeId = null,
        amountMinor = amountMinor,
        budgetMonth = date.take(7),
    )

    private fun pendingTransactionWrite(
        action: String = "UPDATE",
        status: String = "queued",
        serverOperationId: String? = null,
    ) = OutboxOperationEntity(
        operationId = "operation-1",
        idempotencyKey = "key-1",
        budgetId = "budget-1",
        recordType = "transaction",
        recordId = "transaction-1",
        action = action,
        baseRevision = "revision-1",
        baseSnapshotJson = "{}",
        patchJson = "{}",
        optimisticJson = "{}",
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = serverOperationId,
        lastErrorCode = null,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    private fun budgetMutationItem(move: QueuedBudgetReorder) =
        LocalBudgetMutationOutboxItem(
            operationId = move.operationId,
            budgetId = move.budgetId,
            action = move.kind.name,
            recordId = move.itemId,
            patchJson = encodeBudgetReorderQueue(BudgetReorderQueueState().enqueue(move)),
            createdAtEpochMs = 1L,
        )

    private class InMemoryBudgetMutationQueuePersistence(
        var items: List<LocalBudgetMutationOutboxItem> = emptyList(),
        var metadataJson: String? = null,
        var readFailuresRemaining: Int = 0,
    ) : BudgetMutationQueuePersistence {
        var replaceCount = 0
            private set

        var replaceGate: CompletableDeferred<Unit>? = null

        val replaceStarted = CompletableDeferred<Unit>()

        override suspend fun read(): LocalBudgetMutationQueueSnapshot {
            if (readFailuresRemaining > 0) {
                readFailuresRemaining -= 1
                error("temporary local read failure")
            }
            return LocalBudgetMutationQueueSnapshot(items.map(::toEntity), metadataJson)
        }

        override suspend fun replace(
            items: List<LocalBudgetMutationOutboxItem>,
            metadataJson: String,
            supersededOperationIds: Set<String>,
        ) {
            replaceStarted.complete(Unit)
            replaceGate?.let { gate ->
                replaceGate = null
                gate.await()
            }
            replaceCount += 1
            this.items = items
            this.metadataJson = metadataJson
        }

        private fun toEntity(item: LocalBudgetMutationOutboxItem) =
            OutboxOperationEntity(
                operationId = item.operationId,
                idempotencyKey = "budget-mutation:${item.operationId}",
                budgetId = item.budgetId,
                recordType = "budget-mutation",
                recordId = item.recordId,
                action = item.action,
                baseRevision = null,
                baseSnapshotJson = null,
                patchJson = item.patchJson,
                optimisticJson = null,
                optimisticRecordDate = null,
                optimisticAccountId = null,
                optimisticCategoryId = null,
                optimisticPayeeId = null,
                optimisticAmountMinor = null,
                optimisticBudgetMonth = null,
                status = "queued",
                attemptCount = 0,
                serverOperationId = null,
                lastErrorCode = null,
                createdAtEpochMs = item.createdAtEpochMs,
                updatedAtEpochMs = item.createdAtEpochMs,
            )
    }
}
