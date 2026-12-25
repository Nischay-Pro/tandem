package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.budget.accountRecordsWithQueuedEdits
import app.tandemforactual.ui.core.session.budget.applyBudgetTemplate
import app.tandemforactual.ui.core.session.budget.closeBudgetAccount
import app.tandemforactual.ui.core.session.budget.copyBudgetMonth
import app.tandemforactual.ui.core.session.budget.createBudgetAccount
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.budget.deleteBudgetRule
import app.tandemforactual.ui.core.session.budget.disableAutoHold
import app.tandemforactual.ui.core.session.budget.editBudgetRule
import app.tandemforactual.ui.core.session.budget.holdBudgetForNextMonth
import app.tandemforactual.ui.core.session.budget.importStatementTransactions
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budget.moveBudgetAccount
import app.tandemforactual.ui.core.session.budget.moveBudgetMoney
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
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
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.session.transactions.deletesSettled
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.budget.components.BudgetMonthTarget
import app.tandemforactual.ui.feature.budget.components.MoneyMove
import app.tandemforactual.ui.feature.budget.components.applyMoneyMove
import app.tandemforactual.ui.feature.budget.components.restoreHeldAmount
import app.tandemforactual.ui.feature.budget.components.undoMoneyMove
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_rule_needs_connection
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.session_undo_still_sending
import app.tandemforactual.ui.generated.resources.sync_try_again
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionBudgetWritesTest {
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
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(notice))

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
                session.loadLocalRecords("budget-1")
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(second))
                val archived = UndoNotice(11, "Archived".asUiText(), "budget-1", setOf("txn-1"), undo = {})
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(archived))
                session.transactions.undoTransactionDeletes(second)
                val failed = assertNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.session_undo_change_failed), failed.message)
                assertEquals(InlineMessageKind.ERROR, failed.kind)
                assertNull(undoNoticeActionLabel(failed))
                assertEquals(
                    uiText(Res.string.session_undo),
                    undoNoticeActionLabel(UndoNotice(9, "Archived".asUiText(), "budget-1", emptySet(), undo = {})),
                )
                assertNull(undoNoticeActionLabel(UndoNotice(10, "Saved".asUiText(), "budget-1", emptySet())))
                assertTrue(second in session.transactions.undoNotices, "a failed Undo leaves the notice to try again")
                assertFalse(second.id in session.transactions.undoing)
                assertTrue(session.transactions.undoing.begin(second.id))
                assertTrue(checkNotNull(second.applying)())
                assertFalse(session.transactions.undoing.begin(second.id), "a second tap does nothing while Undo works")
                session.transactions.undoTransactionDeletes(second)
                assertEquals(failed, session.transactions.undoNotice)
                session.transactions.undoing.end(second.id)
                session.transactions.dismissUndoNotice(failed.id)
                session.transactions.dismissUndoNotice(second.id)
                session.transactions.undoTransactionDeletes(second)
                assertNull(session.transactions.undoNotice, "an Undo for a notice that is gone does nothing")
            } finally {
                database.close()
            }
        }

    @Test
    fun undoWaitsForADeleteBeingSentAndSaysSoWhenItStaysSent(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.loadLocalRecords("budget-1")
                assertTrue(session.transactions.deleteTransactionsWithUndo("budget-1", setOf("txn-1")))
                val notice = assertNotNull(session.transactions.undoNotice)
                val delete = repository.readPendingWrites("budget-1").single { it.action == "DELETE" }
                assertEquals(1, database.outboxDao().markSending(delete.operationId, 1_000L))

                assertFalse(deletesSettled(repository, "budget-1", setOf("txn-1"), timeoutMillis = 300L))
                assertTrue(deletesSettled(repository, "budget-1", setOf("other")))
                session.transactions.undoTransactionDeletes(notice)

                assertTrue(notice in session.transactions.undoNotices)
                val message = assertNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.session_undo_still_sending), message.message)
                session.stopWork()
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
                assertEquals(setOf("txn-new"), notice.transactionIds)
                assertNotNull(notice.deleteGroup)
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

                val move = MoneyMove.Between("category-1", "category-2", 250, 250, -8_600, "$2.50")
                assertTrue(session.applyMoneyMove(target, move))
                assertTrue(session.applyMoneyMove(target, move.undo()))
                val restored = session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")
                assertEquals(250L, restored["category-1"])
                assertEquals(-8_600L, restored["category-2"])
                val toBudget = MoneyMove.Between("category-1", TO_BUDGET_ID, 100, 9_000, 0, "$1.00")
                assertTrue(session.applyMoneyMove(target, toBudget))
                assertTrue(session.applyMoneyMove(target, toBudget.undo()))
                val restoredFromToBudget = session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")
                assertEquals(9_000L, restoredFromToBudget["category-1"])
                assertNull(restoredFromToBudget[TO_BUDGET_ID])
                val assign = MoneyMove.SetAssigned("category-1", 12_500, 10_000)
                assertTrue(session.applyMoneyMove(target, assign))
                assertEquals(12_500L, session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11")["category-1"])
                assertTrue(session.applyMoneyMove(target, assign.undo()))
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
    fun undoingAnEditThatNeverLeftTheDeviceSendsNothing() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val target = BudgetMonthTarget("budget-1", "2026-11", null)
                val move = MoneyMove.Between("category-1", "category-2", 250, 250, -8_600, "$2.50")
                val assign = MoneyMove.SetAssigned("category-1", 12_500, 10_000)

                suspend fun queued(edit: MoneyMove) =
                    EditIdentity().also { assertTrue(session.applyMoneyMove(target, edit, it)) }.operationId

                suspend fun waiting() = repository.readBudgetMutationQueue().items.size
                listOf(move, assign).forEach { edit ->
                    assertTrue(session.undoMoneyMove(target, edit, queued(edit)))
                    assertEquals(0, waiting())
                    assertEquals(emptyMap(), session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-11"))
                }

                val first = queued(move)
                queued(assign)
                assertTrue(session.undoMoneyMove(target, move, first))
                assertEquals(3, waiting(), "the later amount builds on the move, so its undo follows them")
                assertEquals(
                    first,
                    session.budgetQueue.budgetReorderQueue.moves
                        .last()
                        .undoes,
                )

                val sending = queued(assign.copy(categoryId = "category-9"))
                assertTrue(repository.beginBudgetMutation(sending))
                assertTrue(session.undoMoneyMove(target, assign.copy(categoryId = "category-9"), sending))
                assertEquals(
                    sending,
                    session.budgetQueue.budgetReorderQueue.moves
                        .last()
                        .undoes,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun aQueuedEditKeepsTheTimeItWasMadeThroughLaterSavesAndARestart() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                var time = 1_000L
                val session = TandemMobileSession(TandemApiClient(), database, { time })
                assertTrue(session.budgetEdits.setBudgetCategoryAmount("budget-1", "category-1", "2026-11", 5, null))
                time = 9_000L
                assertTrue(session.budgetEdits.setBudgetCategoryAmount("budget-1", "category-2", "2026-11", 6, null))

                val restarted = TandemMobileSession(TandemApiClient(), database, { 20_000L })
                assertTrue(restarted.budgetQueue.restoreBudgetReorderQueue())
                assertTrue(restarted.budgetEdits.setBudgetCategoryAmount("budget-1", "category-3", "2026-11", 7, null))
                assertEquals(
                    listOf<Long?>(1_000L, 9_000L, 20_000L),
                    restarted.budgetQueue.budgetReorderQueue.moves
                        .map { it.editedAtEpochMs },
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun turningOnAutoHoldReleasesTheMonthsHoldFirstAsActualDoes() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.budgetEdits.setBudgetCategoryCarryover("budget-1", "salary", "2026-11", true, null, resetsHold = true))
                assertTrue(session.budgetEdits.setBudgetCategoryCarryover("budget-1", "bonus", "2026-11", false, null, resetsHold = true))

                val operations =
                    repository.readBudgetMutationQueue().items.flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                val reset = operations.single { it.kind == BudgetReorderKind.RESET_BUDGET_HOLD }
                assertEquals("2026-11", reset.itemId)
                val carryovers = operations.filter { it.kind == BudgetReorderKind.SET_CATEGORY_CARRYOVER }
                assertEquals(listOf("salary", "bonus"), carryovers.map { it.itemId })
                assertTrue(operations.indexOf(reset) < operations.indexOf(carryovers.first()))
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

                queueMonthAndAccountEdits(session)
                queuePayeeAndStatementEdits(session)

                val queued = repository.readBudgetMutationQueue().items
                val operations = queued.flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                assertEquals(22, operations.size)
                assertEquals(
                    queuedWhileSignedOutKinds,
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
                        .accountRecordsWithQueuedEdits("budget-1", emptyList())
                        .single()
                        .displayName,
                )
                val created = operations.single { it.kind == BudgetReorderKind.CREATE_ACCOUNT }
                assertEquals(-25_000L, parseQueuePayload(created.payloadJson)?.longValue(BALANCE_FIELD))
            } finally {
                database.close()
            }
        }

    @Test
    fun bankSyncAndStatementPreviewRequireTandemWhenTheServerIsOffline() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                val session = signedInOfflineSession(database, repository)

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
    fun aRuleSavedOfflineSaysRulesNeedAConnection() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = signedInOfflineSession(database, LocalBudgetRepository(database) { 1_000L })
                val rule = buildJsonObject { put("stage", JsonNull) }

                assertFalse(session.budgetEdits.createBudgetRule("budget-1", rule, null))
                assertEquals(uiText(Res.string.session_rule_needs_connection), session.budgetActionMessage)
                assertFalse(session.budgetEdits.editBudgetRule("budget-1", "rule-1", rule, null))
                assertEquals(uiText(Res.string.session_rule_needs_connection), session.budgetActionMessage)
                assertFalse(session.budgetEdits.deleteBudgetRule("budget-1", "rule-1", null))
                assertEquals(uiText(Res.string.session_rule_needs_connection), session.budgetActionMessage)
            } finally {
                database.close()
            }
        }

    private suspend fun signedInOfflineSession(
        database: TandemDatabase,
        repository: LocalBudgetRepository,
    ): TandemMobileSession {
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
        val preferences = AppPreferencesStore(database)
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
        return session
    }

    private suspend fun queueMonthAndAccountEdits(session: TandemMobileSession) {
        assertTrue(session.budgetEdits.setBudgetCategoryAmount("budget-1", "category-1", "2026-11", 12_500, null))
        assertTrue(session.budgetEdits.setBudgetCategoryCarryover("budget-1", "category-1", "2026-11", true, null))
        assertTrue(session.budgetEdits.copyBudgetMonth("budget-1", "2026-11", null, setOf("category-1")))
        assertTrue(session.budgetEdits.applyBudgetTemplate("budget-1", "2026-11", listOf("category-1" to 9_000), null))
        assertTrue(session.budgetEdits.holdBudgetForNextMonth("budget-1", "2026-11", 500, null))
        assertTrue(session.budgetEdits.resetBudgetHold("budget-1", "2026-11", null))
        assertTrue(session.budgetEdits.disableAutoHold("budget-1", "2026-11", null))
        assertTrue(session.budgetEdits.moveBudgetMoney("budget-1", "2026-11", "category-1", "category-2", 250, null))
        assertTrue(session.budgetEdits.createBudgetAccount("budget-1", "Travel card", false, null, null, balanceMinor = -25_000))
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
                baseOrder = emptyList(),
            ),
        )
    }

    private suspend fun queuePayeeAndStatementEdits(session: TandemMobileSession) {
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
    }

    private val queuedWhileSignedOutKinds =
        setOf(
            BudgetReorderKind.SET_CATEGORY_AMOUNT,
            BudgetReorderKind.SET_CATEGORY_CARRYOVER,
            BudgetReorderKind.COPY_BUDGET_MONTH,
            BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
            BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
            BudgetReorderKind.RESET_BUDGET_HOLD,
            BudgetReorderKind.RESET_INCOME_CARRYOVER,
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
        )
}
