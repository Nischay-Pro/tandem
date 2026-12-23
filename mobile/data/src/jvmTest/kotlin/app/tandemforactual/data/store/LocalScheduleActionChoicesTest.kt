package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class LocalScheduleActionChoicesTest {
    private var time = 100L

    private fun newDatabase(): TandemDatabase =
        openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))

    private fun withRepository(block: suspend (LocalBudgetRepository, TandemDatabase) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                block(LocalBudgetRepository(database) { time }, database)
            } finally {
                database.close()
            }
        }

    private suspend fun LocalBudgetRepository.add(
        id: String,
        action: String,
        fields: String? = null,
        at: Long = time,
    ) = enqueueScheduleAction(
        LocalScheduleActionOutboxItem(
            id,
            "budget-1",
            "schedule-1",
            action,
            fields?.let { """{"fields":$it}""" } ?: """{"id":"$id"}""",
            at,
        ),
    )

    private suspend fun LocalBudgetRepository.stop(id: String) {
        beginScheduleAction(id)
        stopScheduleActionForNewerChange(id)
    }

    private suspend fun LocalBudgetRepository.status(id: String) = findWrite(id)?.status

    @Test
    fun aStoppedDeleteWaitsUnlessItsUndoIsQueued() =
        withRepository { repository, _ ->
            repository.add("delete-1", "delete")
            repository.stop("delete-1")
            assertEquals("rejected", repository.status("delete-1"))
            assertEquals(CHANGED_ON_ANOTHER_DEVICE, repository.findWrite("delete-1")?.lastErrorCode)

            repository.discardWrite("delete-1")
            repository.add("delete-2", "delete", at = 200)
            repository.add("restore", "restore", at = 300)
            repository.stop("delete-2")
            assertEquals("superseded", repository.status("delete-2"))
            assertNull(repository.status("restore"))
        }

    @Test
    fun aStoppedCompleteOrRestartGoesWithItsQueuedReverse() =
        withRepository { repository, _ ->
            repository.add("complete", "complete", at = 100)
            repository.add("restart", "restart", at = 200)
            repository.stop("complete")
            assertEquals("superseded", repository.status("complete"))
            assertNull(repository.status("restart"))

            repository.add("restart-2", "restart", at = 300)
            repository.add("complete-2", "complete", at = 400)
            repository.stop("restart-2")
            assertEquals("superseded", repository.status("restart-2"))
            assertNull(repository.status("complete-2"))

            repository.add("complete-3", "complete", at = 500)
            repository.add("skip", "skip", at = 600)
            repository.stop("complete-3")
            assertEquals("rejected", repository.status("complete-3"))
            assertEquals("queued", repository.status("skip"))
        }

    @Test
    fun aLaterEditOfTheSameDetailsLeavesNothingToAsk() =
        withRepository { repository, _ ->
            repository.add("a", "edit", """{"amountMinor":1,"name":"x"}""", at = 100)
            repository.add("b", "edit", """{"amountRangeMinor":{},"name":"y","date":"z"}""", at = 100)
            repository.stop("a")
            assertEquals("superseded", repository.status("a"))

            repository.add("c", "edit", """{"name":"only"}""", at = 200)
            repository.add("d", "skip", at = 200)
            repository.stop("b")
            assertEquals("rejected", repository.status("b"), "a later edit of fewer details, or a skip, still leaves some of it")
        }

    @Test
    fun aNewEditOrDeleteAnswersOneWaitingForAChoice() =
        withRepository { repository, _ ->
            repository.add("a", "edit", """{"name":"x"}""")
            repository.stop("a")
            repository.add("b", "edit", """{"name":"x"}""", at = 200)
            assertEquals("superseded" to "queued", repository.status("a") to repository.status("b"))

            repository.stop("b")
            repository.add("c", "delete", at = 300)
            assertEquals("superseded" to "queued", repository.status("b") to repository.status("c"))
        }

    @Test
    fun aChosenActionKeepsItsPlaceAndCountsAsMadeNow() =
        withRepository { repository, database ->
            val edit = repository.add("a", "edit", """{"name":"x"}""")
            assertEquals(100L, edit.scheduleActionMadeAt)
            repository.stop("a")

            time = 900L
            val chosen = repository.sendChosenScheduleAction("a")
            assertEquals("queued", chosen.status)
            assertEquals(100L, chosen.createdAtEpochMs)
            assertEquals(900L, database.outboxDao().find("a")?.scheduleActionMadeAt)
            assertFailsWith<InvalidLocalWriteException> { repository.sendChosenScheduleAction("a") }
            assertFailsWith<NoSuchElementException> { repository.sendChosenScheduleAction("missing") }
        }
}
