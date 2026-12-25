package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.data.store.remapPendingPayeeReferences
import app.tandemforactual.ui.core.PAYEE_NOT_CREATED
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.remapCreatedIds
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.schedules.rejectActionsWaitingForPayee
import app.tandemforactual.ui.core.session.schedules.schedulePayeeId
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineSessionWritesTest {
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
                assertTrue(session.queueSchedule("schedule-post", "post", expectedNextDate = "2026-11-15"))
                assertTrue(session.queueSchedule("schedule-skip", "skip", expectedNextDate = "2026-11-16"))
                assertTrue(
                    session.queueSchedule(
                        "schedule-edit",
                        "edit",
                        fields = Json.parseToJsonElement("""{"name":"Offline insurance"}""").jsonObject,
                    ),
                )
                assertTrue(session.queueSchedule("schedule-delete", "delete"))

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
    fun aScheduleUsingAPayeeCreatedOfflineSwapsInTheRealPayeeOnceItExists() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                assertFalse(session.isAuthenticated)

                val localPayeeId = session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null)
                assertNotNull(localPayeeId)
                assertTrue(
                    session.queueSchedule(
                        "schedule-new",
                        "create",
                        fields = Json.parseToJsonElement("""{"name":"Rent","payeeId":"$localPayeeId"}""").jsonObject,
                    ),
                )
                assertTrue(
                    session.queueSchedule(
                        "schedule-other",
                        "create",
                        fields = Json.parseToJsonElement("""{"name":"Gym","payeeId":"other-payee"}""").jsonObject,
                    ),
                )
                assertTrue(
                    repository.readBudgetMutationQueue().items.any {
                        decodeBudgetReorderQueue(it.patchJson).moves.any { move -> move.kind == BudgetReorderKind.CREATE_PAYEE }
                    },
                )

                assertEquals(1, repository.remapPendingPayeeReferences("budget-1", localPayeeId, "real-payee"))

                val payees =
                    repository.readScheduleActionQueue().associate { operation ->
                        operation.recordId to
                            Json
                                .parseToJsonElement(operation.patchJson)
                                .jsonObject
                                .getValue("fields")
                                .jsonObject
                                .getValue("payeeId")
                                .jsonPrimitive.content
                    }
                assertEquals(mapOf("schedule-new" to "real-payee", "schedule-other" to "other-payee"), payees)
            } finally {
                database.close()
            }
        }

    @Test
    fun aRejectedPayeeCreationEndsTheSchedulesWaitingForItAndLeavesTheOthers() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val localPayeeId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null))
                session.queueSchedule(
                    "schedule-new",
                    "create",
                    Json.parseToJsonElement("""{"name":"Rent","payeeId":"$localPayeeId"}""").jsonObject,
                )
                session.queueSchedule(
                    "schedule-other",
                    "create",
                    Json.parseToJsonElement("""{"name":"Gym","payeeId":"other-payee"}""").jsonObject,
                )
                session.schedules.refreshScheduleActionQueue("budget-1")

                session.schedules.rejectActionsWaitingForPayee(repository, "budget-1", localPayeeId)

                val statuses = session.schedules.pendingScheduleActions.associate { it.recordId to it.status }
                assertEquals(mapOf("schedule-new" to "rejected", "schedule-other" to "queued"), statuses)
                assertEquals(
                    PAYEE_NOT_CREATED,
                    session.schedules.pendingScheduleActions
                        .single { it.recordId == "schedule-new" }
                        .lastErrorCode,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun aScheduleUsingAnOfflinePayeeIsHeldBackFromTheSenderUntilThePayeeIsRemapped() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val localPayeeId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null))
                session.queueSchedule(
                    "schedule-new",
                    "create",
                    Json.parseToJsonElement("""{"name":"Rent","payeeId":"$localPayeeId"}""").jsonObject,
                )
                session.schedules.refreshScheduleActionQueue("budget-1")

                val before = session.schedules.pendingScheduleActions.single()
                assertEquals(localPayeeId, before.schedulePayeeId())

                repository.remapPendingPayeeReferences("budget-1", localPayeeId, "real-payee")
                session.schedules.refreshScheduleActionQueue("budget-1")

                assertEquals(
                    "real-payee",
                    session.schedules.pendingScheduleActions
                        .single()
                        .schedulePayeeId(),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun aCreatedPayeeRefreshesTheWaitingScheduleQueueAndWakesTheSender() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val localPayeeId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null))
                session.queueSchedule(
                    "schedule-new",
                    "create",
                    Json.parseToJsonElement("""{"name":"Rent","payeeId":"$localPayeeId"}""").jsonObject,
                )
                session.schedules.refreshScheduleActionQueue("budget-1")
                val before = session.schedules.scheduleActionRetrySignal
                val request =
                    QueuedBudgetReorder(
                        "budget-1",
                        "payees",
                        BudgetReorderKind.CREATE_PAYEE,
                        localPayeeId,
                        null,
                        emptyList(),
                        null,
                        name = "Corner Market",
                    )

                session.budgetQueue.remapCreatedIds(request, null, null, "real-payee", null)

                assertEquals(
                    "real-payee",
                    session.schedules.pendingScheduleActions
                        .single()
                        .schedulePayeeId(),
                )
                assertTrue(session.schedules.scheduleActionRetrySignal > before)
            } finally {
                database.close()
            }
        }

    private fun splitLinesOf(body: String): List<JsonObject> {
        val parsed = Json.parseToJsonElement(body).jsonObject
        return parsed.getValue("subtransactions").jsonArray.map { it.jsonObject }
    }

    @Test
    fun offBudgetAccountsTakeTransactionsWithoutACategory() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    seedOwnedBudget(
                        database,
                        listOf(
                            cachedRecord("account", "car", "car-revision-1", """{"id":"car","name":"Honda","offbudget":true}"""),
                            cachedRecord("category", "category-1", "category-revision-1", """{"id":"category-1","name":"Groceries"}"""),
                        ),
                    )
                val session = signedOutSession(database)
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
                        splitLines =
                            listOf(
                                NewSplitPart(-75_000L, "category-removed-after-selection"),
                                NewSplitPart(-75_000L, "another-removed-category"),
                            ),
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val queued = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                assertEquals(-150_000L, queued.optimisticAmountMinor)
                assertTrue(""""category":null""" in queued.patchJson)
                assertTrue(""""category":null""" in queued.optimisticJson.orEmpty())
                assertNull(queued.optimisticCategoryId)
                listOf(queued.patchJson, queued.optimisticJson.orEmpty()).forEach { body ->
                    val lines = splitLinesOf(body)
                    assertEquals(listOf(-75_000L, -75_000L), lines.map { it.getValue("amount").jsonPrimitive.long })
                    assertEquals(listOf(JsonNull, JsonNull), lines.map { it["category"] })
                }

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "car",
                        payeeId = null,
                        categoryId = "category-removed-after-selection",
                        amountText = "-20.00",
                        dateText = "2026-11-13",
                        notes = "Fuel",
                        encryptionPassword = null,
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val plain = repository.readPendingWrites("budget-1").single { it.optimisticAmountMinor == -2_000L }
                assertFalse("subtransactions" in plain.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun theFirstSaveAfterTheNewPayeeWasCreatedGoesOutWithTheRealPayee() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, listOf(checkingAccount, foodCategory))
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                val localPayeeId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Baeckerei Sommer", null))
                val create =
                    QueuedBudgetReorder(
                        "budget-1",
                        "payees",
                        BudgetReorderKind.CREATE_PAYEE,
                        localPayeeId,
                        null,
                        emptyList(),
                        null,
                        name = "Baeckerei Sommer",
                    )
                session.budgetQueue.remapCreatedIds(create, null, null, "payee-real", null)
                session.loadLocalRecords("budget-1")

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "checking",
                        payeeId = localPayeeId,
                        categoryId = "food",
                        amountText = "-7.40",
                        dateText = "2026-11-12",
                        notes = "",
                        encryptionPassword = null,
                    ),
                    session.transactionWriteMessage?.toString(),
                )

                val queued = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                assertEquals(JsonPrimitive("payee-real"), Json.parseToJsonElement(queued.patchJson).jsonObject["payee"])
            } finally {
                database.close()
            }
        }

    @Test
    fun aSplitLinePayeeCreatedOfflineIsRewrittenWhenTheCreateFinishes() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, listOf(checkingAccount, foodCategory))
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                val localPayeeId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Baeckerei Sommer", null))
                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "checking",
                        payeeId = null,
                        categoryId = null,
                        amountText = "-10.00",
                        dateText = "2026-11-12",
                        notes = "",
                        encryptionPassword = null,
                        splitLines = listOf(NewSplitPart(-600L, "food", payeeId = localPayeeId), NewSplitPart(-400L, "food")),
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val create =
                    QueuedBudgetReorder(
                        "budget-1",
                        "payees",
                        BudgetReorderKind.CREATE_PAYEE,
                        localPayeeId,
                        null,
                        emptyList(),
                        null,
                        name = "Baeckerei Sommer",
                    )

                session.budgetQueue.remapCreatedIds(create, null, null, "payee-real", null)

                val queued = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                assertTrue("payee-real" in queued.patchJson)
                assertFalse(localPayeeId in queued.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun aNewTransactionLetsRulesChangeItsCategoryOnlyWhenAsked() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    seedOwnedBudget(
                        database,
                        listOf(
                            checkingAccount,
                            foodCategory,
                        ),
                    )
                val session = signedOutSession(database)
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
                val repository =
                    seedOwnedBudget(
                        database,
                        listOf(
                            checkingAccount,
                            foodCategory,
                            cachedRecord("category", "home", "home-revision-1", """{"id":"home","name":"Home"}"""),
                        ),
                    )
                val session = signedOutSession(database)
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
                        splitLines = listOf(NewSplitPart(-600L, "food", "milk", "corner-shop"), NewSplitPart(-400L, "home")),
                    ),
                    session.transactionWriteMessage?.toString(),
                )
                val queuedCreate = repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }
                assertLinesKeepNotesAndOwnPayee(queuedCreate.patchJson)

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
                    lines.map {
                        it.jsonObject
                            .getValue("amount")
                            .jsonPrimitive.content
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
            try {
                val repository =
                    seedOwnedBudget(
                        database,
                        listOf(
                            cachedRecord(
                                "account",
                                "account-1",
                                "account-revision-1",
                                """{"id":"account-1","name":"Checking","offbudget":false}""",
                            ),
                            cachedRecord("category-group", "group-1", "group-revision-1", """{"id":"group-1","name":"Daily"}"""),
                            cachedRecord(
                                "category",
                                "category-1",
                                "category-revision-1",
                                """{"id":"category-1","name":"Groceries","group":"group-1"}""",
                            ),
                        ),
                    )
                val session = signedOutSession(database)

                assertFalse(session.isAuthenticated)
                session.loadLocalRecords("budget-1")
                val localPayeeId = session.budgetEdits.createBudgetPayee("budget-1", "Corner Market", null)
                assertNotNull(localPayeeId)

                assertTrue(session.createGroceries(localPayeeId, "12.50", "Groceries"))
                assertNull(session.transactionWriteMessage)
                assertEquals(uiText(Res.string.session_transaction_saved_waiting), session.transactions.undoNotice?.message)
                assertEquals(InlineMessageKind.INFO, session.transactions.undoNotice?.kind)

                assertTrue(session.createGroceries(localPayeeId, "-0.02", "Spending"), session.transactionWriteMessage?.toString())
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

    private fun assertLinesKeepNotesAndOwnPayee(patchJson: String) {
        val lines =
            Json
                .parseToJsonElement(patchJson)
                .jsonObject
                .getValue("subtransactions")
                .jsonArray
                .map { it.jsonObject }
        assertEquals("milk", lines[0].getValue("notes").jsonPrimitive.content)
        assertEquals("corner-shop", lines[0].getValue("payee").jsonPrimitive.content)
        assertEquals(setOf("amount", "category"), lines[1].keys)
    }

    private suspend fun TandemMobileSession.queueSchedule(
        scheduleId: String,
        action: String,
        fields: JsonObject? = null,
        expectedNextDate: String? = null,
    ) = schedules.manageBudgetSchedule(
        budgetId = "budget-1",
        scheduleId = scheduleId,
        action = action,
        name = null,
        encryptionPassword = null,
        fields = fields,
        expectedNextDate = expectedNextDate,
    )

    private suspend fun TandemMobileSession.createGroceries(
        payeeId: String,
        amountText: String,
        notes: String,
    ) = transactions.createTransaction(
        budgetId = "budget-1",
        accountId = "account-1",
        payeeId = payeeId,
        categoryId = "category-1",
        amountText = amountText,
        dateText = "2026-11-12",
        notes = notes,
        encryptionPassword = null,
    )

    private val checkingAccount =
        cachedRecord("account", "checking", "checking-revision-1", """{"id":"checking","name":"Checking","offbudget":false}""")

    private val foodCategory = cachedRecord("category", "food", "food-revision-1", """{"id":"food","name":"Food"}""")
}
