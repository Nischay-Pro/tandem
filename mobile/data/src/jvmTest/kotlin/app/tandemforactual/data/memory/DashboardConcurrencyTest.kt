package app.tandemforactual.data.memory

import androidx.room3.Room
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class DashboardConcurrencyTest {
    @Test
    fun theOpenDashboardShowsAResultWhileTransactionsKeepArrivingInASmallHeap() {
        val file = File.createTempFile("dashboard-concurrency", ".db")
        try {
            fill(file)
            val java = File(System.getProperty("java.home"), "bin/java").path
            val process =
                ProcessBuilder(
                    java,
                    "-Xmx${HEAP_MB}m",
                    "-cp",
                    System.getProperty("java.class.path"),
                    "app.tandemforactual.data.memory.DashboardConcurrencyProbeKt",
                    file.path,
                ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS), output)
            assertEquals(0, process.exitValue(), output)
            assertTrue("done ${HEAP_MB}MB" in output, output)
            assertTrue("mostActive=1" in output, output)
            assertTrue(Regex("shownWhileWriting=[1-9]").containsMatchIn(output), output)
            assertTrue("lastResultIsFinalState=true" in output, output)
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
                (0 until PROBE_TRANSACTIONS).chunked(CHUNK).forEach { chunk ->
                    database.budgetRecordDao().putAll(
                        chunk.map { i ->
                            val date =
                                java.time.LocalDate
                                    .of(2021, 1, 1)
                                    .plusDays((i % DAYS).toLong())
                            val body =
                                """{"id":"t$i","account":"checking","date":"$date","amount":-${1_000 + i % AMOUNTS},""" +
                                    """"payee":"p${i % PAYEES}",""" +
                                    """"category":"groceries","notes":"Weekly shop number $i","importedPayee":"CARD PURCHASE $i"}"""
                            BudgetRecordEntity(
                                "budget",
                                "transaction",
                                "t$i",
                                body,
                                "r$i",
                                null,
                                false,
                                false,
                                "g",
                                date.toString(),
                                "checking",
                                "groceries",
                                "p${i % PAYEES}",
                                -1_000L - i % AMOUNTS,
                                null,
                            )
                        },
                    )
                }
            } finally {
                database.close()
            }
        }

    private companion object {
        const val HEAP_MB = 128
        const val TIMEOUT_SECONDS = 600L
        const val CHUNK = 5_000
        const val DAYS = 2_190
        const val AMOUNTS = 9_000
        const val PAYEES = 600
    }
}
