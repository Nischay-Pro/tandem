package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyEdit
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.data.store.recoverInterruptedSyncWrites
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.session.budget.dispatch
import app.tandemforactual.ui.core.session.budget.retryBudgetMutation
import app.tandemforactual.ui.core.session.budget.sendBudgetMutationAgain
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.NewSplitPart
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Changes a closed app left in its copy, saved there with their outcome but not yet settled on the queue. */
internal abstract class HeldChangeFixtures : InterruptedSendFixtures() {
    /** A change, and what another device sees before it and once it's made exactly once. */
    protected class Change(
        val name: String,
        val before: Seen,
        val after: Seen,
        val prepare: suspend Rig.() -> Unit = {},
        val queue: suspend Rig.() -> Unit,
    )

    /** What a second device reads after downloading the budget. */
    protected data class Seen(
        val food: Long = 0,
        val rent: Long = 0,
        val savingsAccounts: Int = 0,
        val expenses: Int = 0,
        val bills: Int = 0,
    )

    protected val move =
        Change("move", Seen(food = ASSIGNED), Seen(food = ASSIGNED - MOVED, rent = MOVED), { assignFood() }) { queueMove() }

    protected val amount = Change("amount", Seen(), Seen(food = ASSIGNED)) { queueAmount() }

    private val account = Change("account", Seen(), Seen(savingsAccounts = 1)) { queueAccount() }

    protected val expense = Change("expense", Seen(), Seen(expenses = 1)) { queueExpense() }

    private val bill =
        Change("posted bill", Seen(), Seen(bills = 1)) {
            assertTrue(session.schedules.manageBudgetSchedule(BUDGET, SCHEDULE, POST_ACTION, null, SEALED_COPY_PASSWORD, posted, due))
        }

    protected val changes = listOf(move, amount, account, expense, bill)

    /** The budget as a device that has none of it yet downloads it. */
    protected suspend fun Rig.elsewhere(): List<RemoteBudgetRecord> {
        val second = TandemApiClient(http = server.http, budgetFiles = SealedFilesOnDisk())
        second.signInWithPassword(FIRST_SERVER, "test", "Laptop")
        return DirectBudgetSyncRemote(second).readSnapshot(BUDGET, SEALED_COPY_PASSWORD).records
    }

    protected suspend fun Rig.seen(): Seen {
        val records = elsewhere()
        val transactions = records.filter { it.recordType == "transaction" }
        return Seen(
            food = records.budgeted(food),
            rent = records.budgeted(rent),
            savingsAccounts = records.count { it.recordType == "account" && "\"$SAVINGS\"" in it.bodyJson },
            expenses = transactions.count { it.amountMinor == EXPENSE },
            bills = transactions.count { it.amountMinor == BILL },
        )
    }

    protected fun List<RemoteBudgetRecord>.budgeted(category: String): Long = figure(category, "budgeted")

    protected fun List<RemoteBudgetRecord>.figure(
        category: String,
        name: String,
    ): Long =
        Json
            .parseToJsonElement(single { it.recordType == "budget-month" && month in it.recordId }.bodyJson)
            .jsonObject
            .getValue("categoryGroups")
            .jsonArray
            .flatMap { it.jsonObject.getValue("categories").jsonArray }
            .map { it.jsonObject }
            .first { it.getValue("id").jsonPrimitive.content == category }
            .getValue(name)
            .jsonPrimitive.content
            .toLong()

    /** What the device's copy says about each of [writes], so a test never passes because nothing was saved. */
    protected suspend fun Rig.assertCopy(
        expected: CopyEdit,
        writes: List<OutboxOperationEntity>,
    ) = writes.forEach {
        assertEquals(expected, api.budgetCopyEdit(BUDGET, it.operationId, SEALED_COPY_PASSWORD, it.updatedAtEpochMs), it.action)
    }

    /** Queues [change] offline. */
    protected suspend fun Rig.cutOff(change: Change) {
        change.prepare(this)
        amountsBefore = server.amountsWritten()
        server.down = true
        change.queue(this)
        server.down = false
    }

    /** Saves what was queued in the copy, as a send does, with uploads failing as the server is set up to. */
    protected suspend fun Rig.keepInCopy(writes: List<OutboxOperationEntity>) {
        writes.sortedBy { it.createdAtEpochMs }.forEach { write ->
            try {
                if (write.recordType == "budget-mutation") {
                    val moves = session.budgetQueue.budgetReorderQueue.moves
                    val queued = moves.single { it.operationId == write.operationId }
                    session.budgetQueue.dispatch(queued)
                } else {
                    saveInCopy(listOf(write))
                }
            } catch (_: TandemApiException) {
                // Saved on the device; only the upload failed.
            } catch (_: BudgetSyncRemoteException) {
                // The same for an entry.
            }
        }
    }

    /** As a start that can't open the copy leaves them: nobody can tell whether they were made. */
    protected suspend fun Rig.leaveUnsure() {
        repository().recoverInterruptedBudgetMutations { null }
        repository().recoverInterruptedSyncWrites()
    }

    /** Saved on the device and never uploaded. */
    protected suspend fun Rig.saveWithoutUpload(): List<OutboxOperationEntity> {
        val writes = markSending()
        server.uploadsFail = true
        keepInCopy(writes)
        server.uploadsFail = false
        assertCopy(CopyEdit.UNSENT, writes)
        return writes
    }

    protected suspend fun Rig.startAgain() {
        session.stopWork()
        restart()
        unlock()
        checkNotNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
        val queued = repository().readPendingWrites(BUDGET).filter { it.status in setOf("queued", "sending") }
        sendUntil(queued, locked = false) { statuses -> statuses.all { it == "committed" } }
        session.loadLocalRecords(BUDGET)
    }

    /**
     * What a person does with a change still "Status unknown": "Check Actual", "Send again" when that can't tell, then
     * "Use my change" if it's stopped. Nothing when no change is left unsure.
     */
    protected suspend fun Rig.askAgainWhereUnsure() {
        val queue = session.budgetQueue
        repository().readPendingWrites(BUDGET).filter { it.status == "uncertain" }.forEach { write ->
            val id = write.operationId
            session.loadLocalRecords(BUDGET)
            queue.reviewedOperationIds += id
            queue.retryBudgetMutation(id)
            await { id in queue.cannotTellOperationIds || status(id) != "uncertain" }
            queue.sendBudgetMutationAgain(id)
            await { status(id) != "uncertain" }
            sendUntil(listOf(write), locked = false) { nothingOnItsWay() }
            if (status(id) == "rejected") {
                session.loadLocalRecords(BUDGET)
                queue.retryBudgetMutation(id)
                await { status(id) != "rejected" }
                sendUntil(listOf(write), locked = false) { nothingOnItsWay() }
            }
        }
    }

    /** A retry can replace the change with another, so every waiting one counts. */
    private suspend fun Rig.nothingOnItsWay() =
        repository().readPendingWrites(BUDGET).none { it.status == "queued" || it.status == "sending" }

    private suspend fun Rig.status(operationId: String) = repository().findWrite(operationId)?.status

    /** Gives up quietly on a state that never comes, so the test's own comparison shows what is there instead. */
    private suspend fun await(done: suspend () -> Boolean) {
        withTimeoutOrNull(WAIT_MILLIS) {
            while (!done()) {
                Snapshot.sendApplyNotifications()
                delay(100)
            }
        }
    }

    private fun EncryptedActualServer.amountsWritten() = received().count { it == "zero_budgets.amount" }

    protected suspend fun Rig.assertMadeOnce(change: Change) {
        assertEquals(emptyList(), waiting(), change.name)
        assertEquals(change.after, seen(), change.name)
        // Setting the same figure twice reads like once, so what arrived is counted too.
        if (change == amount) assertEquals(1, server.amountsWritten() - amountsBefore)
    }

    /** A new category and money assigned to it, both queued offline; returns the category's change, left mid-send. */
    protected suspend fun Rig.queueFlights(group: String): List<OutboxOperationEntity> {
        server.down = true
        queue(BudgetReorderKind.CREATE_CATEGORY, "new-category", """{}""", "Flights", group)
        val created = markSending()
        queue(BudgetReorderKind.SET_CATEGORY_AMOUNT, "new-category", """{"month":"$month","amountMinor":$ASSIGNED}""")
        server.down = false
        return created
    }

    protected suspend fun Rig.assertFlightsOnce() {
        assertEquals(emptyList(), waiting())
        val records = elsewhere()
        val flights = records.single { it.recordType == "category" && "\"Flights\"" in it.bodyJson }.recordId
        assertEquals(ASSIGNED, records.budgeted(flights))
    }

    protected suspend fun Rig.queueTransfer(payee: String) {
        val today = LocalDate.now().toString()
        assertTrue(
            session.transactions.createTransaction(
                BUDGET,
                account,
                payee,
                null,
                "-7.77",
                today,
                "",
                SEALED_COPY_PASSWORD,
                isTransfer = true,
            ),
            session.transactionWriteMessage?.toString(),
        )
    }

    /** A second account for transfers to go to; returns the payee that stands for it. */
    protected suspend fun Rig.transferPayee(): String {
        val savings = tablet.createBudgetAccount(BUDGET, SAVINGS, false, null, SEALED_COPY_PASSWORD)
        session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
        session.loadLocalRecords(BUDGET)
        return repository().findRecords(BUDGET, "payee").single { savings in checkNotNull(it.remoteJson) }.recordId
    }

    protected suspend fun Rig.queueSplit() {
        val today = LocalDate.now().toString()
        val lines = listOf(NewSplitPart(FOOD_PART, food), NewSplitPart(RENT_PART, rent))
        assertTrue(
            session.transactions.createTransaction(
                BUDGET,
                account,
                null,
                null,
                "-7.77",
                today,
                "",
                SEALED_COPY_PASSWORD,
                splitLines = lines,
            ),
            session.transactionWriteMessage?.toString(),
        )
    }

    /** The entries' amounts and what they took from Food and Rent, as a second device reads them. */
    protected suspend fun Rig.entries(): String {
        val records = elsewhere()
        val amounts = records.filter { it.recordType == "transaction" }.mapNotNull { it.amountMinor }.filter { it != 0L }
        return "amounts=${amounts.sorted()} food=${records.figure(food, "spent")} rent=${records.figure(rent, "spent")}"
    }

    protected suspend fun Rig.syncWhileUploadsFail() {
        try {
            session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
        } catch (_: BudgetSyncRemoteException) {
            // A waiting entry can't go out yet.
        }
    }

    protected suspend fun Rig.downloadAgain() = session.downloadBudgetAgain(BUDGET, newVaults(), SEALED_COPY_PASSWORD)

    protected suspend fun Rig.downloadAnyway() = session.downloadBudgetAgain(BUDGET, newVaults(), SEALED_COPY_PASSWORD, true)

    protected suspend fun Rig.assignFood() {
        api.setBudgetCategoryAmount(BUDGET, food, month, ASSIGNED, SEALED_COPY_PASSWORD, "assigned")
        session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
        session.loadLocalRecords(BUDGET)
    }

    protected suspend fun Rig.waiting() = repository().readPendingWrites(BUDGET).map { "${it.status}:${it.lastErrorCode}" }

    protected fun Rig.newVaults() =
        object : EncryptedBudgetVault by LockedVault {
            override fun deleteCurrent(budgetId: String) {
                replaceVault()
            }

            override suspend fun create(
                budgetId: String,
                password: String,
            ): PendingEncryptedBudget {
                val fresh = replaceVault()
                return object : PendingEncryptedBudget {
                    override val database: TandemDatabase = fresh

                    override suspend fun commit() = Unit

                    override suspend fun discard() = Unit
                }
            }
        }
}
