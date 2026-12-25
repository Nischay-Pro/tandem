package app.tandemforactual.data.memory

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.storedRecord
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class BackgroundMemoryTest {
    @Test
    fun theWidgetsAndAlertsReadFiftyOneThousandTransactionsInASmallHeap() {
        val file = File.createTempFile("background-memory", ".db")
        try {
            fill(file)
            val java = File(System.getProperty("java.home"), "bin/java").path
            val process =
                ProcessBuilder(
                    java,
                    "-Xmx${HEAP_MB}m",
                    "-cp",
                    System.getProperty("java.class.path"),
                    "app.tandemforactual.data.memory.BackgroundMemoryProbeKt",
                    file.path,
                ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS), output)
            assertEquals(0, process.exitValue(), output)
            assertTrue("done ${HEAP_MB}MB" in output, output)
        } finally {
            file.delete()
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
        }
    }

    private fun fill(file: File) =
        runBlocking {
            val database =
                openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))
            try {
                val records =
                    listOf(
                        storedRecord("account", "checking", """{"id":"checking","name":"Everyday Checking"}""", "Everyday Checking"),
                        storedRecord("category", "groceries", """{"id":"groceries","name":"Groceries"}""", "Groceries"),
                    ) +
                        (0 until PROBE_TRANSACTIONS).map { index ->
                            val day =
                                java.time.LocalDate
                                    .of(2021, 1, 1)
                                    .plusDays((index % DAYS).toLong())
                            val category = if (index % UNCATEGORIZED_EVERY == 0) "" else ""","category":"groceries""""
                            storedRecord(
                                "transaction",
                                "t$index",
                                """{"id":"t$index","account":"checking","date":"$day","amount":-${1_000 + index % AMOUNTS},""" +
                                    """"payee":"p${index % PAYEES}"$category,"notes":"Weekly shop number $index"}""",
                            )
                        }
                LocalBudgetRepository(database, today = { "2026-12-24" }, now = { 1L })
                    .applyFullSnapshot(budgetId = "budget", generation = "g", cursor = "1", expectedCheckpoint = null, records = records)
            } finally {
                database.close()
            }
        }

    private companion object {
        const val HEAP_MB = 64
        const val TIMEOUT_SECONDS = 300L
        const val DAYS = 2_190
        const val AMOUNTS = 9_000
        const val PAYEES = 600
        const val UNCATEGORIZED_EVERY = 9
    }
}
