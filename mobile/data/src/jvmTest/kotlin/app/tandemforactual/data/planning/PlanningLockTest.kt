package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val TIMEOUT_MILLIS = 5_000L

/** Runs what a coroutine starts with and nothing after, as the dispatcher of a screen that has gone can. */
private class StopsAfterStart : CoroutineDispatcher() {
    private var started = false

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        if (!started) {
            started = true
            block.run()
        }
    }
}

class PlanningLockTest {
    @Test
    fun aReaderWhoseDispatcherStopsDoesNotKeepTheLock() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "budget", PlanningCipher(PlanningCipher.newKey())) { 1L }
                CoroutineScope(StopsAfterStart()).launch { store.history(1) }

                withTimeout(TIMEOUT_MILLIS) { store.history(1) }
                Unit
            } finally {
                database.close()
            }
        }
}
