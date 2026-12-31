package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a closed app left sending in an encrypted budget is recovered once the budget is unlocked, in every queue. */
@RunWith(RobolectricTestRunner::class)
internal class InterruptedSendRecoveryTest : InterruptedSendFixtures() {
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

    /** A start that recovers both queues and closes before either sends. */
    private suspend fun Rig.startAndClose() {
        restart()
        unlock()
        session.schedules.restoreScheduleActionQueue()
        session.budgetQueue.restoreBudgetReorderQueue()
        session.stopWork()
    }
}
