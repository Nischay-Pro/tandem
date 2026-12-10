package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.flow.AgeOfMoney
import app.tandemforactual.data.flow.AgeOfMoneyPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class AgeOfMoneyReaderTest {
    @Test
    fun ageOfMoneyReadsTheBudgetOnThisDevice() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                val records =
                    listOf(
                        "transaction" to """{"id":"t1","account":"a1","amount":20000,"date":"2026-03-01"}""",
                        "transaction" to """{"id":"t2","account":"a1","amount":-10000,"date":"2026-03-11","payee":"p1"}""",
                        "transaction" to """{"id":"t3","account":"a1","amount":-5000,"date":"2026-03-12","payee":"p2"}""",
                        "payee" to """{"id":"p1","name":"Cafe"}""",
                        "payee" to """{"id":"p2","name":"","transfer_acct":"a2"}""",
                        "account" to """{"id":"a1","name":"Checking"}""",
                        "account" to """{"id":"a2","name":"Savings"}""",
                    )
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records = records.mapIndexed { i, (type, body) -> RemoteBudgetRecord("budget", type, "r$i", "v$i", body, "g") },
                )

                assertEquals(
                    AgeOfMoney(10, listOf(AgeOfMoneyPoint("2026-03", 10))),
                    repository.readAgeOfMoney("budget", "2026-03-20", 1),
                )
            } finally {
                database.close()
            }
        }
}
