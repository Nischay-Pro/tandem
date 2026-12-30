package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WaitingEditsLoadOrderTest {
    private val statements: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

    private inner class Recording(
        private val driver: SQLiteDriver,
    ) : SQLiteDriver {
        override fun open(fileName: String): SQLiteConnection {
            val connection = driver.open(fileName)
            return object : SQLiteConnection by connection {
                override fun prepare(sql: String): SQLiteStatement = connection.prepare(sql).also { statements += sql }
            }
        }
    }

    @Test
    fun aReloadReadsTheWaitingEditsAfterTheSlowerLists() =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(Recording(AndroidSQLiteDriver()))
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.observedBudgetId = "budget-1"
                statements.clear()

                session.loadLocalRecords("budget-1")
                session.stopWork()

                val read = synchronized(statements) { statements.filter { it.startsWith("SELECT") } }
                val waiting = read.indexOfLast { "FROM sync_outbox" in it }
                val lastList = read.indexOfLast { "FROM budget_records" in it }
                assertTrue(waiting > lastList, "waiting edits read at $waiting, a record list still at $lastList")
            } finally {
                database.close()
            }
        }
}
