package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class WatchBudgetLedgerTest {
    private fun withStore(block: suspend (AppPreferencesStore) -> Unit) =
        runBlocking {
            val database =
                openTandemDatabase(
                    Room
                        .inMemoryDatabaseBuilder<TandemDatabase>()
                        .setQueryCoroutineContext(Dispatchers.IO),
                )
            try {
                block(AppPreferencesStore(database))
            } finally {
                database.close()
            }
        }

    @Test
    fun aBudgetKeepsItsTagAndEveryBudgetHasItsOwn() =
        withStore { store ->
            val first = store.watchBudgetTag("budget-a")

            assertEquals(first, store.watchBudgetTag("budget-a"))
            assertNotEquals(first, store.watchBudgetTag("budget-b"))
            assertEquals(16, first.length)
            assertFalse("budget-a" in first)
        }

    @Test
    fun anEntryAddedIsRememberedAndOthersAreNot() =
        withStore { store ->
            assertFalse(store.watchEntryWasAdded("entry-1"))

            store.rememberWatchEntryAdded("entry-1")
            store.rememberWatchEntryAdded("entry-1")

            assertTrue(store.watchEntryWasAdded("entry-1"))
            assertFalse(store.watchEntryWasAdded("entry-2"))
        }

    @Test
    fun onlyTheNewestEntriesAreKept() =
        withStore { store ->
            repeat(205) { store.rememberWatchEntryAdded("entry-$it") }

            assertFalse(store.watchEntryWasAdded("entry-0"))
            assertTrue(store.watchEntryWasAdded("entry-5"))
            assertTrue(store.watchEntryWasAdded("entry-204"))
        }

    @Test
    fun anAddThatStartedLeavesAMarkUntilItIsAddedOrTakenBack() =
        withStore { store ->
            assertFalse(store.watchEntryMayHaveBeenAdded("entry-1"))

            store.markWatchEntryAttempted("entry-1")
            assertTrue(store.watchEntryMayHaveBeenAdded("entry-1"))
            assertFalse(store.watchEntryWasAdded("entry-1"))

            store.clearWatchEntryAttempt("entry-1")
            assertFalse(store.watchEntryMayHaveBeenAdded("entry-1"))

            store.markWatchEntryAttempted("entry-2")
            store.rememberWatchEntryAdded("entry-2")
            assertTrue(store.watchEntryWasAdded("entry-2"))
            assertFalse(store.watchEntryMayHaveBeenAdded("entry-2"))
        }

    @Test
    fun theOldestIdDropsOutAtTheLimitAndAMarkTakesItsPlaceLikeAnAdd() =
        withStore { store ->
            repeat(199) { store.rememberWatchEntryAdded("entry-$it") }
            store.markWatchEntryAttempted("entry-new")
            assertTrue(store.watchEntryWasAdded("entry-0"))
            assertTrue(store.watchEntryMayHaveBeenAdded("entry-new"))

            store.markWatchEntryAttempted("entry-newer")

            assertFalse(store.watchEntryWasAdded("entry-0"))
            assertTrue(store.watchEntryWasAdded("entry-1"))
            assertTrue(store.watchEntryMayHaveBeenAdded("entry-new"))
            assertTrue(store.watchEntryMayHaveBeenAdded("entry-newer"))

            store.clearWatchEntryAttempt("entry-newer")
            assertFalse(store.watchEntryMayHaveBeenAdded("entry-newer"))
            assertTrue(store.watchEntryWasAdded("entry-1"))
        }
}
