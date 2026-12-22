package app.tandemforactual.ui.core.watch

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.NOW
import app.tandemforactual.ui.TODAY
import app.tandemforactual.ui.core.WATCH_SHOWN_BUDGET
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class WatchRefreshTest {
    private val encrypted = mapOf("selectedBudgetId" to BUDGET, "selectedBudget" to "Household", "selectedBudgetEncrypted" to "true")

    @Test
    fun aLockedEncryptedBudgetLeavesTheNumbersTheWatchAlreadyShows() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted)
            publishToWatch(database, visible()) {}
            assertEquals(BUDGET, shownBudget(database))

            assertTrue(refresh(database, afterUnlock = true).isEmpty())
            assertTrue(refresh(database, afterUnlock = false).isEmpty())

            AppPreferencesStore(database).save(encrypted + WatchSettings(summaryAfterUnlock = false).toPreferences() + LOCK)
            assertTrue(refresh(database, afterUnlock = true).isEmpty())
            assertEquals(BUDGET, shownBudget(database))
        }

    @Test
    fun aWatchWithoutNumbersForTheOpenBudgetIsToldItIsLocked() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted)
            assertEquals(listOf(WatchState.LOCKED), refresh(database, afterUnlock = true).map { it?.state })
            assertEquals("", shownBudget(database))

            publishToWatch(database, visible()) {}
            AppPreferencesStore(database).save(encrypted + ("selectedBudgetId" to "budget-2"))
            assertEquals(listOf(WatchState.LOCKED), refresh(database, afterUnlock = false).map { it?.state })
        }

    @Test
    fun appLockThatWaitsForAnUnlockStillShowsLocked() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted + LOCK)
            publishToWatch(database, visible()) {}

            assertTrue(refresh(database, afterUnlock = false).isEmpty())
            assertEquals(listOf(WatchState.LOCKED), refresh(database, afterUnlock = true).map { it?.state })
            assertEquals("", shownBudget(database))
        }

    @Test
    fun closingTheBudgetClearsTheWatch() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted)
            publishToWatch(database, visible()) {}
            AppPreferencesStore(database).save(emptyMap())

            assertEquals(listOf<WatchSummary?>(null), refresh(database, afterUnlock = false))
            assertEquals("", shownBudget(database))
        }

    @Test
    fun aBudgetWhoseOwnerSignedOutLeavesTheWatchEvenWhileItWaitsForAnUnlock() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.save(encrypted + LOCK)
            publishToWatch(database, visible()) {}
            store.claimBudgets("owner", listOf(BUDGET))
            store.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, "nobody")

            assertEquals(listOf<WatchSummary?>(null), refresh(database, afterUnlock = false))
        }

    @Test
    fun aReadableBudgetSendsFreshNumbers() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted - "selectedBudgetEncrypted")

            val sent = refresh(database, afterUnlock = false, readable = true)

            assertEquals(listOf(WatchState.VISIBLE), sent.map { it?.state })
            assertEquals(BUDGET, shownBudget(database))
        }

    @Test
    fun aHiddenAmountsSummaryCountsAsShownButNoneDoesNot() =
        withDatabase { database ->
            AppPreferencesStore(database).save(encrypted)
            publishToWatch(database, visible().withoutAmounts()) {}
            assertEquals(BUDGET, shownBudget(database))

            publishToWatch(database, null) {}
            assertEquals("", shownBudget(database))
        }

    private suspend fun refresh(
        database: TandemDatabase,
        afterUnlock: Boolean,
        readable: Boolean = false,
    ): List<WatchSummary?> {
        val sent = mutableListOf<WatchSummary?>()
        refreshWatch(
            database,
            afterUnlock,
            TODAY,
            NOW,
            openBudget = {
                if (!readable) throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, "locked")
                database
            },
        ) { sent += it }
        return sent
    }

    private suspend fun shownBudget(database: TandemDatabase) = AppPreferencesStore(database).read()[WATCH_SHOWN_BUDGET]

    private fun visible() = WatchSummary(WatchSummary.VERSION, WatchState.VISIBLE, "Household", NOW, leftToSpendMinor = 32000)

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }

    private companion object {
        val LOCK = "biometricLockEnabled" to "true"
    }
}
