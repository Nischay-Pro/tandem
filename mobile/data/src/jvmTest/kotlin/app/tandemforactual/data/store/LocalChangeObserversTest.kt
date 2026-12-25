package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class LocalChangeObserversTest {
    private val records =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Everyday Checking"}""", "Everyday Checking"),
            storedRecord("category", "groceries", """{"id":"groceries","name":"Groceries"}""", "Groceries"),
            storedRecord("payee", "market", """{"id":"market","name":"Corner Market"}""", "Corner Market"),
            storedRecord("transaction", "t1", """{"id":"t1","account":"checking","date":"2026-12-01","amount":-4200,"payee":"market"}"""),
        )

    @Test
    fun theBudgetsRecordsSignalAtTheStartAndOnceAfterEachWriteOrBurstOnceSettled() =
        withStoredBudget(records) { repository ->
            val dao = repository.database.budgetRecordDao()
            val transaction = repository.findRecords("budget", "transaction").single()
            val signals = Channel<Unit>(Channel.UNLIMITED)
            coroutineScope {
                val watching = launch { repository.observeRecordChanges("budget").collect { signals.send(it) } }

                assertNotNull(withTimeout(WAIT_MS) { signals.receive() })
                assertNull(withTimeoutOrNull(QUIET_MS) { signals.receive() })

                dao.put(transaction.copy(amountMinor = -5_000L))
                assertNotNull(withTimeout(WAIT_MS) { signals.receive() })

                repeat(BURST) { dao.put(transaction.copy(recordId = "t$it-$BURST", amountMinor = -1_000L - it)) }
                assertNotNull(withTimeout(WAIT_MS) { signals.receive() })
                assertNull(withTimeoutOrNull(QUIET_MS) { signals.receive() })

                dao.put(repository.findRecords("budget", "category").single().copy(displayName = "Food"))
                assertNotNull(withTimeout(WAIT_MS) { signals.receive() })

                dao.put(repository.findRecords("budget", "payee").single().copy(displayName = "Corner Market Ltd"))
                assertNotNull(withTimeout(WAIT_MS) { signals.receive() })
                watching.cancel()
            }
        }

    @Test
    fun aBurstThatNeverPausesStillSignalsAndOneThatStopsSignalsOnce() =
        runBlocking {
            val steady =
                flow {
                    repeat(STEADY_VALUES) {
                        emit(it)
                        delay(STEADY_GAP_MS)
                    }
                }.settled(QUIET_FOR_MS, MAX_WAIT_MS).toList()
            val short = flow { repeat(BURST) { emit(it) } }.settled(QUIET_FOR_MS, MAX_WAIT_MS).toList()

            assertTrue(steady.size in MIN_STEADY..MAX_STEADY, "${steady.size}")
            assertEquals(1, short.size)
        }

    private companion object {
        const val WAIT_MS = 10_000L
        const val QUIET_MS = 500L
        const val BURST = 5
        const val STEADY_VALUES = 60
        const val STEADY_GAP_MS = 20L
        const val QUIET_FOR_MS = 100L
        const val MAX_WAIT_MS = 400L
        const val MIN_STEADY = 2
        const val MAX_STEADY = 6
    }
}
