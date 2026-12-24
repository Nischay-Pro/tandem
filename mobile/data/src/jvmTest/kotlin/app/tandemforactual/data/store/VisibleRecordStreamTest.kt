package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class VisibleRecordStreamTest {
    private val household =
        (1..7).map { i ->
            storedRecord("transaction", "t$i", """{"id":"t$i","account":"checking","amount":-${i * 6348},"date":"2026-03-0$i"}""")
        }

    private fun withFileBudget(block: suspend (LocalBudgetRepository) -> Unit) =
        runBlocking {
            val file = File.createTempFile("stream", ".db")
            val database =
                openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database, today = { "2026-03-20" }, now = { 1L })
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records = household,
                )
                block(repository)
            } finally {
                database.close()
                file.delete()
            }
        }

    @Test
    fun aWriteDuringTheReadNeitherWaitsForItNorChangesIt() =
        withFileBudget { repository ->
            val seen = mutableListOf<String>()
            var written = false
            repository.forEachVisibleRecord("budget", "transaction") { record ->
                seen += record.recordId
                if (!written) {
                    written = true
                    runBlocking(Dispatchers.IO) {
                        withTimeout(WRITE_SECONDS * MILLIS) {
                            repository.applyFullSnapshot(
                                budgetId = "budget",
                                generation = "g2",
                                cursor = "2",
                                expectedCheckpoint = BudgetSyncCheckpoint("g", "1"),
                                records = household.take(2).map { it.copy(generation = "g2") },
                            )
                        }
                    }
                }
            }

            assertEquals(household.map { it.recordId }.sorted(), seen.sorted())
            assertEquals(2, repository.findRecords("budget", "transaction").size)
        }

    @Test
    fun cancellingStopsTheReadAndFreesTheConnection() =
        withFileBudget { repository ->
            var count = 0
            lateinit var reading: Job
            coroutineScope {
                reading =
                    launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
                        repository.forEachVisibleRecord("budget", "transaction") {
                            count += 1
                            if (count == STOP_AT) reading.cancel()
                        }
                    }
                reading.start()
            }

            assertTrue(reading.isCancelled)
            assertEquals(STOP_AT, count)
            assertEquals(household.size, repository.findRecords("budget", "transaction").size)
        }

    @Test
    fun anExceptionEndsTheReadAndFreesTheConnection() =
        withFileBudget { repository ->
            assertFailsWith<IllegalStateException> {
                repository.forEachVisibleRecord("budget", "transaction") { error("stop") }
            }

            assertEquals(household.size, repository.findRecords("budget", "transaction").size)
        }

    private companion object {
        const val STOP_AT = 3
        const val WRITE_SECONDS = 30L
        const val MILLIS = 1_000L
    }
}
