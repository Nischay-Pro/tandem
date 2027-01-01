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
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.session.budget.persistBudgetReorderQueueMutation
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.transactions.createTransaction
import java.time.LocalDate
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

/** An encrypted budget with a closed app's changes left sending, for the tests of what a later start does with them. */
internal abstract class InterruptedSendFixtures {
    protected val due = LocalDate.now().plusDays(10).toString()
    protected val month = LocalDate.now().toString().take(MONTH_LENGTH)

    protected val posted = buildJsonObject { put("transactionId", "posted-bill") }

    protected suspend fun Rig.queueAccount() = queue(BudgetReorderKind.CREATE_ACCOUNT, "new-account", """{"name":"$SAVINGS"}""")

    protected suspend fun Rig.queueAmount() =
        queue(BudgetReorderKind.SET_CATEGORY_AMOUNT, food, """{"month":"$month","amountMinor":$ASSIGNED}""")

    protected suspend fun Rig.queueMove() =
        queue(
            BudgetReorderKind.MOVE_BUDGET_MONEY,
            "$food:$rent",
            """{"month":"$month","fromCategoryId":"$food","toCategoryId":"$rent","amountMinor":$MOVED}""",
        )

    protected suspend fun Rig.queueExpense() {
        val today = LocalDate.now().toString()
        assertTrue(
            session.transactions.createTransaction(BUDGET, account, null, food, "-7.77", today, "", SEALED_COPY_PASSWORD),
            session.transactionWriteMessage?.toString(),
        )
    }

    protected suspend fun Rig.queue(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String,
        name: String? = null,
        parentGroupId: String? = null,
    ) {
        val edit =
            QueuedBudgetReorder(
                BUDGET,
                "budget-$month",
                kind,
                itemId,
                null,
                emptyList(),
                // As in the app, which has no password for an unencrypted budget to wait for after a restart.
                SEALED_COPY_PASSWORD.takeIf { encrypted },
                name = name,
                parentGroupId = parentGroupId,
                payloadJson = payload,
            )
        assertTrue(session.budgetQueue.persistBudgetReorderQueueMutation { it.enqueue(edit) })
    }

    /** Everything waiting is left as a closed app would leave it, part way through being sent. */
    protected suspend fun Rig.markSending(): List<OutboxOperationEntity> {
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

    protected suspend fun Rig.statuses(writes: List<OutboxOperationEntity>) = writes.map { repository().findWrite(it.operationId)?.status }

    /** The server takes each change as its send would have, with no outcome recorded on the device's queue. */
    protected suspend fun Rig.saveInCopy(writes: List<OutboxOperationEntity>) {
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

    protected suspend fun Rig.sendUntil(
        writes: List<OutboxOperationEntity>,
        locked: Boolean = true,
        done: suspend (List<String?>) -> Boolean,
    ) = coroutineScope {
        val senders =
            listOf(
                launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() },
                launch(Dispatchers.Default) { session.schedules.processQueuedScheduleActions() },
            )
        try {
            if (locked) unlock()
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

    protected suspend fun Rig.budgeted(category: String): Long {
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

    protected class Rig(
        val encrypted: Boolean,
        val main: TandemDatabase,
        val server: EncryptedActualServer,
        val tablet: TandemApiClient,
    ) {
        val files = SealedFilesOnDisk()
        private val vaults = mutableListOf(newDatabase())
        val vault get() = vaults.last()

        /** Where an unencrypted budget keeps its rows. */
        private val store get() = if (encrypted) vault else main

        var amountsBefore = 0
        lateinit var api: TandemApiClient
        lateinit var session: TandemMobileSession
        var account = ""
        var food = ""
        var rent = ""

        fun repository() = checkNotNull(session.repository)

        /** A vault holding what this one does, as locking closes this one. */
        suspend fun reopenVault() {
            val writes = LocalBudgetRepository(vault) { 1_000L }.budgetWrites(BUDGET)
            vaults += newDatabase()
            seed()
            LocalBudgetRepository(vault) { 1_000L }.importBudgetWrites(writes)
        }

        /** The empty vault a new download keeps the unsent edits in; [unlock] opens it from then on. */
        fun replaceVault() = newDatabase().also { vaults += it }

        suspend fun seed() = seedCachedBudget(LocalBudgetRepository(store) { 1_000L }, AppPreferencesStore(store), withPendingWrite = false)

        fun closeVaults() = vaults.forEach { it.close() }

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
            if (!encrypted) return session.loadLocalRecords(BUDGET)
            val vault =
                object : EncryptedBudgetVault by LockedVault {
                    override fun hasStore(budgetId: String) = true

                    override suspend fun open(
                        budgetId: String,
                        password: String,
                        vaultKey: ByteArray?,
                    ) = this@Rig.vault
                }
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, BUDGET, SEALED_COPY_PASSWORD))
        }
    }

    protected fun withBudget(
        encrypted: Boolean = true,
        block: suspend Rig.() -> Unit,
    ) = runBlocking {
        val main = newDatabase()
        val server = EncryptedActualServer(encrypted = encrypted)
        var opened: Rig? = null
        try {
            val tablet = TandemApiClient(http = server.http, budgetFiles = SealedFilesOnDisk())
            tablet.signInWithPassword(FIRST_SERVER, "test", "Tablet")
            val rig = Rig(encrypted, main, server, tablet).also { opened = it }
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
            rig.seed()
            AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            rig.restart()
            rig.unlock()
            checkNotNull(rig.session.synchronize(BUDGET, password))
            rig.session.loadLocalRecords(BUDGET)
            try {
                rig.block()
            } finally {
                // A sync left waiting for the server would keep the process-wide lock from every later test.
                rig.session.stopWork()
            }
        } finally {
            main.close()
            opened?.closeVaults()
        }
    }

    protected companion object {
        const val BUDGET = "budget-1"
        const val OTHER_BUDGET = "budget-2"
        const val SCHEDULE = "car-service"
        const val SAVINGS = "Holiday savings"
        const val MONTH_LENGTH = 7
        const val ASSIGNED = 50_000L
        const val MOVED = 20_000L
        const val NEWER = 70_000L
        const val EXPENSE = -777L
        const val BILL = -3_300L
        const val FOOD_PART = -500L
        const val RENT_PART = -277L
        const val WAIT_MILLIS = 30_000L
    }
}
