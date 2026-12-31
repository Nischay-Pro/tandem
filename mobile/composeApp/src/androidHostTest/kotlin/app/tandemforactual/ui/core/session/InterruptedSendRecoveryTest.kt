package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.api.client.moveMoneyBetweenCategories
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.session.budget.persistBudgetReorderQueueMutation
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.transactions.createTransaction
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a closed app left sending in an encrypted budget is recovered once the budget is unlocked, in every queue. */
@RunWith(RobolectricTestRunner::class)
class InterruptedSendRecoveryTest {
    private val due = LocalDate.now().plusDays(10).toString()
    private val month = LocalDate.now().toString().take(MONTH_LENGTH)

    @Test
    fun whatEveryQueueLeftSendingBeforeSavingItIsSentOnceAfterUnlocking() = interrupted(savedFirst = false)

    @Test
    fun whatTheCopySavedBeforeTheAppClosedIsNeverAppliedTwice() = interrupted(savedFirst = true)

    @Test
    fun aSecondStartThatClosesBeforeSendingChangesNothing() = interrupted(savedFirst = true, closedAgain = true)

    private fun interrupted(
        savedFirst: Boolean,
        closedAgain: Boolean = false,
    ) = withBudget {
        server.down = true
        queuePost()
        queueAmount()
        queueMove()
        queueExpense()
        val waiting = markSending()
        server.down = false
        if (savedFirst) saveInCopy(waiting)
        if (closedAgain) startAndClose()

        restart()
        sendUntil(waiting) { statuses -> statuses.all { it == "committed" } }

        session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
        session.loadLocalRecords(BUDGET)
        assertEquals(2, repository().findRecords(BUDGET, "transaction").count { !it.remoteDeleted }, "a payment and a bill")
        assertEquals(listOf(30_000L, 20_000L), listOf(budgeted(food), budgeted(rent)))
        val schedule =
            repository()
                .findRecords(BUDGET, "schedule")
                .single()
                .remoteJson
                .orEmpty()
        val next = LocalDate.parse(due).plusMonths(1)
        assertTrue(next.toString() in schedule, schedule)
    }

    @Test
    fun budgetEditsStayUnknownAndUnsentWhenTheCopyCanNotBeRead() =
        withBudget {
            server.down = true
            queueAmount()
            queueMove()
            val waiting = markSending()
            server.down = false

            restart()
            files.unreadable = true
            sendUntil(waiting) { statuses -> statuses.none { it == "sending" } }
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            session.loadLocalRecords(BUDGET)

            assertEquals(List(2) { "uncertain" }, statuses(waiting))
            assertEquals(listOf(0L, 0L), listOf(budgeted(food), budgeted(rent)))
        }

    @Test
    fun whatActualAlreadyHasIsNotAppliedAgainWhenTheCopyHasToBeDownloadedAnew() =
        withBudget {
            server.down = true
            queueAccount()
            queueAmount()
            queueMove()
            val waiting = markSending()
            server.down = false
            saveInCopy(waiting)

            restart()
            files.unreadable = true
            sendUntil(waiting) { statuses -> statuses.none { it == "sending" } }
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            session.loadLocalRecords(BUDGET)

            assertEquals(2, repository().findRecords(BUDGET, "account").count { !it.remoteDeleted }, "${statuses(waiting)}")
            assertEquals(listOf(30_000L, 20_000L), listOf(budgeted(food), budgeted(rent)))
        }

    @Test
    fun anAmountChangedLaterOnAnotherDeviceStaysAfterTheInterruptedOneIsSentAgain() =
        withBudget {
            server.down = true
            queueAmount()
            val waiting = markSending()
            server.down = false
            tablet.setBudgetCategoryAmount(BUDGET, food, month, NEWER, SEALED_COPY_PASSWORD, "newer")

            restart()
            sendUntil(waiting) { statuses -> statuses.none { it == "sending" || it == "queued" } }
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            session.loadLocalRecords(BUDGET)

            assertEquals(NEWER, budgeted(food))
            val stopped = repository().findWrite(waiting.single().operationId)
            assertEquals("rejected" to CHANGED_ON_ANOTHER_DEVICE, stopped?.status to stopped?.lastErrorCode)
        }

    @Test
    fun eachEncryptedBudgetRecoversOnlyItsOwnSendsAndNeverOneUnderWay() =
        runBlocking {
            val main = newDatabase()
            val first = newDatabase()
            val second = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), main, System::currentTimeMillis)
                assertTrue(session.schedules.restoreScheduleActionQueue())
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                leaveSending(first, BUDGET, "a")
                leaveSending(second, OTHER_BUDGET, "b")
                listOf(Triple(BUDGET, first, "a"), Triple(OTHER_BUDGET, second, "b"), Triple(BUDGET, first, "c"))
                    .forEach { (budgetId, vault, id) ->
                        session.bindEncryptedBudgetDatabase(budgetId, null)
                        if (id == "c") leaveSending(vault, budgetId, id)
                        session.bindEncryptedBudgetDatabase(budgetId, vault)

                        session.schedules.sendMutex.lock()
                        session.schedules.restoreScheduleActionQueue()
                        assertEquals("sending", session.repository?.findWrite("post-$id")?.status)
                        session.schedules.sendMutex.unlock()
                        session.schedules.restoreScheduleActionQueue()

                        assertEquals("queued", session.repository?.findWrite("post-$id")?.status, id)
                        val listed = session.schedules.pendingScheduleActions
                        assertEquals(setOf(budgetId), listed.map { it.budgetId }.toSet())
                        assertEquals(if (id == "c") listOf("post-a", "post-c") else listOf("post-$id"), listed.map { it.operationId })
                        if (id == "a") assertEquals("sending", repository(second).findWrite("post-b")?.status)
                    }
                session.stopWork()
            } finally {
                main.close()
                first.close()
                second.close()
            }
        }

    private fun repository(database: TandemDatabase) = LocalBudgetRepository(database) { System.currentTimeMillis() }

    private suspend fun leaveSending(
        vault: TandemDatabase,
        budgetId: String,
        id: String,
    ) {
        val repository = repository(vault)
        val made = System.currentTimeMillis()
        repository.enqueueScheduleAction(
            LocalScheduleActionOutboxItem("post-$id", budgetId, "schedule-$id", POST_ACTION, """{"expectedNextDate":"$due"}""", made),
        )
        assertTrue(repository.beginScheduleAction("post-$id"))
    }

    private val posted = buildJsonObject { put("transactionId", "posted-bill") }

    private suspend fun Rig.queuePost() =
        assertTrue(
            session.schedules.manageBudgetSchedule(
                BUDGET,
                SCHEDULE,
                POST_ACTION,
                null,
                SEALED_COPY_PASSWORD,
                posted,
                expectedNextDate = due,
            ),
            session.budgetActionMessage?.toString(),
        )

    private suspend fun Rig.queueAccount() = queue(BudgetReorderKind.CREATE_ACCOUNT, "new-account", """{"name":"$SAVINGS"}""")

    private suspend fun Rig.queueAmount() =
        queue(BudgetReorderKind.SET_CATEGORY_AMOUNT, food, """{"month":"$month","amountMinor":$ASSIGNED}""")

    private suspend fun Rig.queueMove() =
        queue(
            BudgetReorderKind.MOVE_BUDGET_MONEY,
            "$food:$rent",
            """{"month":"$month","fromCategoryId":"$food","toCategoryId":"$rent","amountMinor":$MOVED}""",
        )

    private suspend fun Rig.queueExpense() {
        val today = LocalDate.now().toString()
        assertTrue(
            session.transactions.createTransaction(BUDGET, account, null, food, "-7.77", today, "", SEALED_COPY_PASSWORD),
            session.transactionWriteMessage?.toString(),
        )
    }

    private suspend fun Rig.queue(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String,
    ) {
        val edit =
            QueuedBudgetReorder(BUDGET, "budget-$month", kind, itemId, null, emptyList(), SEALED_COPY_PASSWORD, payloadJson = payload)
        assertTrue(session.budgetQueue.persistBudgetReorderQueueMutation { it.enqueue(edit) })
    }

    /** Everything waiting is left as a closed app would leave it, part way through being sent. */
    private suspend fun Rig.markSending(): List<OutboxOperationEntity> {
        session.stopWork()
        val writes = repository().readPendingWrites(BUDGET)
        writes.forEach {
            when (it.recordType) {
                "schedule-action" -> assertTrue(repository().beginScheduleAction(it.operationId))
                "budget-mutation" -> assertTrue(repository().beginBudgetMutation(it.operationId))
                else -> assertNotNull(repository().claimNextWrite(BUDGET))
            }
        }
        assertEquals(List(writes.size) { "sending" }, statuses(writes))
        return writes
    }

    /** A start that recovers both queues and closes before either sends. */
    private suspend fun Rig.startAndClose() {
        restart()
        unlock()
        session.schedules.restoreScheduleActionQueue()
        session.budgetQueue.restoreBudgetReorderQueue()
        session.stopWork()
    }

    private suspend fun Rig.statuses(writes: List<OutboxOperationEntity>) = writes.map { repository().findWrite(it.operationId)?.status }

    /** The server takes each change as its send would have, with no outcome recorded on the device's queue. */
    private suspend fun Rig.saveInCopy(writes: List<OutboxOperationEntity>) {
        writes.sortedBy { it.createdAtEpochMs }.forEach { write ->
            val id = write.operationId
            when {
                write.recordType == "schedule-action" -> {
                    api.manageBudgetSchedule(BUDGET, SCHEDULE, POST_ACTION, null, SEALED_COPY_PASSWORD, posted, due, id)
                }

                write.recordType == "transaction" -> {
                    DirectBudgetSyncRemote(api).submitOperation(checkNotNull(repository().findWrite(id)), SEALED_COPY_PASSWORD)
                }

                write.action == BudgetReorderKind.CREATE_ACCOUNT.name -> {
                    api.createBudgetAccount(BUDGET, SAVINGS, false, null, SEALED_COPY_PASSWORD, id)
                }

                "fromCategoryId" in write.patchJson -> {
                    api.moveMoneyBetweenCategories(BUDGET, month, food, rent, MOVED, SEALED_COPY_PASSWORD, id)
                }

                else -> {
                    api.setBudgetCategoryAmount(BUDGET, food, month, ASSIGNED, SEALED_COPY_PASSWORD, id)
                }
            }
        }
    }

    private suspend fun Rig.sendUntil(
        writes: List<OutboxOperationEntity>,
        done: (List<String?>) -> Boolean,
    ) = coroutineScope {
        val senders =
            listOf(
                launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() },
                launch(Dispatchers.Default) { session.schedules.processQueuedScheduleActions() },
            )
        try {
            unlock()
            val finished =
                withTimeoutOrNull(WAIT_MILLIS) {
                    while (!done(statuses(writes))) {
                        Snapshot.sendApplyNotifications()
                        session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
                        delay(100)
                    }
                }
            assertNotNull(finished, "still ${writes.map { repository().findWrite(it.operationId)?.run { recordType to status } }}")
        } finally {
            senders.forEach { it.cancelAndJoin() }
        }
    }

    private suspend fun Rig.budgeted(category: String): Long {
        val record = repository().findRecords(BUDGET, "budget-month").single { month in it.recordId }
        return Json
            .parseToJsonElement(checkNotNull(record.remoteJson))
            .jsonObject
            .getValue("categoryGroups")
            .jsonArray
            .flatMap { it.jsonObject.getValue("categories").jsonArray }
            .map { it.jsonObject }
            .first { it.getValue("id").jsonPrimitive.content == category }
            .getValue("budgeted")
            .jsonPrimitive.content
            .toLong()
    }

    private class Rig(
        val main: TandemDatabase,
        private val vaultDatabase: TandemDatabase,
        val server: EncryptedActualServer,
        val tablet: TandemApiClient,
    ) {
        val files = SealedFilesOnDisk()
        lateinit var api: TandemApiClient
        lateinit var session: TandemMobileSession
        var account = ""
        var food = ""
        var rent = ""

        fun repository() = checkNotNull(session.repository)

        /** A new process over the same databases and copy, with the budget still locked. */
        suspend fun restart() {
            api = TandemApiClient(http = server.http, budgetFiles = files)
            session =
                TandemMobileSession(
                    api,
                    main,
                    System::currentTimeMillis,
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            session.restoreStoredSession()
            session.schedules.restoreScheduleActionQueue()
            session.budgetQueue.restoreBudgetReorderQueue()
        }

        suspend fun unlock() {
            val vault =
                object : EncryptedBudgetVault by LockedVault {
                    override fun hasStore(budgetId: String) = true

                    override suspend fun open(
                        budgetId: String,
                        password: String,
                        vaultKey: ByteArray?,
                    ) = vaultDatabase
                }
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, BUDGET, SEALED_COPY_PASSWORD))
        }
    }

    private fun withBudget(block: suspend Rig.() -> Unit) =
        runBlocking {
            val main = newDatabase()
            val vault = newDatabase()
            try {
                val server = EncryptedActualServer()
                val tablet = TandemApiClient(http = server.http, budgetFiles = SealedFilesOnDisk())
                tablet.signInWithPassword(FIRST_SERVER, "test", "Tablet")
                val rig = Rig(main, vault, server, tablet)
                val password = SEALED_COPY_PASSWORD
                val group = tablet.createBudgetCategoryGroup(BUDGET, "Home", false, password, "group")
                rig.food = tablet.createBudgetCategory(BUDGET, group, "Food", password, "food")
                rig.rent = tablet.createBudgetCategory(BUDGET, group, "Rent", password, "rent")
                rig.account = tablet.createBudgetAccount(BUDGET, "Joint current", false, null, password)
                val fields =
                    buildJsonObject {
                        put("accountId", rig.account)
                        put("amountOp", "is")
                        put("amountMinor", -3300)
                        put(
                            "date",
                            buildJsonObject {
                                put("frequency", "monthly")
                                put("start", due)
                            },
                        )
                    }
                tablet.manageBudgetSchedule(BUDGET, SCHEDULE, "create", "Car service plan", password, fields)
                seedCachedBudget(LocalBudgetRepository(vault) { 1_000L }, AppPreferencesStore(vault), withPendingWrite = false)
                AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                rig.restart()
                rig.unlock()
                checkNotNull(rig.session.synchronize(BUDGET, password))
                rig.session.loadLocalRecords(BUDGET)
                rig.block()
                rig.session.stopWork()
            } finally {
                main.close()
                vault.close()
            }
        }

    private companion object {
        const val BUDGET = "budget-1"
        const val OTHER_BUDGET = "budget-2"
        const val SCHEDULE = "car-service"
        const val SAVINGS = "Holiday savings"
        const val MONTH_LENGTH = 7
        const val ASSIGNED = 50_000L
        const val MOVED = 20_000L
        const val NEWER = 70_000L
        const val WAIT_MILLIS = 30_000L
    }
}
