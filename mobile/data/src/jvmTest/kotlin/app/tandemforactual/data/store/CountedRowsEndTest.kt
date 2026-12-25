package app.tandemforactual.data.store

import androidx.sqlite.SQLiteException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

class CountedRowsEndTest {
    private val records =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Joint checking"}""", "Joint checking"),
            storedRecord("payee", "traders", """{"id":"traders","name":"Trader Joe's"}""", "Trader Joe's"),
            storedRecord("transaction", "t1", """{"id":"t1","account":"checking","date":"2026-12-01","amount":-6348,"payee":"traders"}"""),
            storedRecord("transaction", "t2", """{"id":"t2","account":"checking","date":"2026-12-02","amount":-4120,"payee":"traders"}"""),
            storedRecord("transaction", "t3", """{"id":"t3","account":"checking","date":"2026-12-03","amount":-1800,"payee":"traders"}"""),
        )

    private fun failsAfterOneRow(
        error: Exception,
        currentAfterwards: Boolean,
    ): () -> Boolean {
        var checks = 0
        return {
            when (++checks) {
                1 -> true
                2 -> throw error
                else -> currentAfterwards
            }
        }
    }

    @Test
    fun cancellingAReadInProgressCancelsItInsteadOfEndingItQuietly() =
        withStoredBudget(records) { repository ->
            var finished = false
            val reading =
                coroutineScope {
                    launch(Dispatchers.Default) {
                        val own = currentCoroutineContext().job
                        repository.findCountedTransactions("budget", emptyList()) {
                            own.cancel()
                            true
                        }
                        finished = true
                    }
                }

            assertTrue(reading.isCancelled)
            assertFalse(finished)
        }

    @Test
    fun aSqliteFailureWhileTheRepositoryIsStillCurrentIsRaised() =
        withStoredBudget(records) { repository ->
            val error = SQLiteException("disk image is malformed")

            assertFailsWith<SQLiteException> {
                repository.findCountedTransactions("budget", emptyList(), failsAfterOneRow(error, currentAfterwards = true))
            }
        }

    @Test
    fun aSqliteFailureOfARepositoryNoLongerCurrentEndsQuietly() =
        withStoredBudget(records) { repository ->
            val ended = repository.findCountedTransactions("budget", emptyList(), failsAfterOneRow(SQLiteException("closed"), false))

            assertNull(ended)
        }

    @Test
    fun anIllegalStateWhileTheRepositoryIsStillCurrentIsRaised() =
        withStoredBudget(records) { repository ->
            val error = IllegalStateException("connection pool is closed")

            assertFailsWith<IllegalStateException> {
                repository.findCountedTransactions("budget", emptyList(), failsAfterOneRow(error, currentAfterwards = true))
            }
        }

    @Test
    fun anIllegalStateOfARepositoryNoLongerCurrentEndsQuietly() =
        withStoredBudget(records) { repository ->
            val ended = repository.findCountedTransactions("budget", emptyList(), failsAfterOneRow(IllegalStateException("closed"), false))

            assertNull(ended)
        }

    @Test
    fun aReadWhoseRepositoryStaysCurrentCountsEveryRow() =
        withStoredBudget(records) { repository ->
            val rows = repository.findCountedTransactions("budget", emptyList()) { true }

            assertEquals(3, rows?.size)
        }
}
