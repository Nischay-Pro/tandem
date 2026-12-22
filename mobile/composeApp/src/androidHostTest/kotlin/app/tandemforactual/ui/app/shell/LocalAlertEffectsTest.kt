package app.tandemforactual.ui.app.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readSyncCheckpoint
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalAlertEffectsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val main = databases.open()
    private val vault = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
    private val store = AppPreferencesStore(main)
    private val state = AppState().apply { upcomingBillAlerts = true }
    private val posted = CopyOnWriteArrayList<LocalAlert>()
    private val tomorrow = ActualDates.addDays(platformTodayIsoDate(), 1)
    private var clock = 1_000L

    private fun bill(
        name: String,
        completed: Boolean = false,
    ) = name to """{"name":"$name","next_date":"$tomorrow","amount":-1500,"completed":$completed}"""

    /** Saves [bills] as what a sync of [budgetId] leaves in [database]. */
    private fun save(
        budgetId: String,
        vararg bills: Pair<String, String>,
        database: TandemDatabase = main,
    ) = runBlocking {
        val now = ++clock
        val repository = LocalBudgetRepository(database) { now }
        val records = bills.map { (id, json) -> RemoteBudgetRecord(budgetId, "schedule", id, "r$now", json, "g$now") }
        repository.applyFullSnapshot(budgetId, "g$now", "c$now", repository.readSyncCheckpoint(budgetId), records)
    }

    /** Shows [budgetId]'s copy from [database], as its observation does once it is open. */
    private fun load(
        budgetId: String,
        database: TandemDatabase = main,
    ) {
        val repository = LocalBudgetRepository(database) { clock }
        val (sync, schedules) = runBlocking { repository.readSyncState(budgetId) to repository.findRecords(budgetId, "schedule") }
        composeTestRule.runOnIdle {
            session.budgetStorage = if (database === main) null else session.BudgetStorage(database, budgetId)
            session.budgetDisplaySettings = BudgetDisplaySettings("EUR", "€", 2, "comma-dot", false, "before", false)
            session.budgetDisplaySettingsBudgetId = budgetId
            session.scheduleRecords = schedules
            session.localSyncState = sync
        }
    }

    private fun select(budgetId: String) =
        composeTestRule.runOnIdle {
            state.selectedBudgetId = budgetId
            state.budgetDisplaySettings = null
        }

    private fun finishSync(budgetId: String) = composeTestRule.runOnIdle { session.syncCompleteBudgetId = budgetId }

    private fun show() = composeTestRule.setContent { LocalAlertEffects({ posted += it }, state, session, store) }

    private fun awaitPosted(count: Int) = composeTestRule.waitUntil(5_000) { posted.size >= count }

    @Test
    fun aSavedCopyAnnouncesNothingUntilASyncFinishes() {
        save(FIRST, bill("Rent"))
        state.selectedBudgetId = FIRST
        show()
        load(FIRST)
        composeTestRule.waitForIdle()
        assertEquals(emptyList(), posted.toList())

        save(FIRST, bill("Rent", completed = true), bill("Gym"))
        load(FIRST)
        finishSync(FIRST)
        awaitPosted(1)

        assertTrue(posted.single().message.startsWith("Gym is due soon for €15.00"), posted.single().message)
    }

    @Test
    fun laterSyncsAnnounceOnlyNewBillsAndNeverLoseOne() {
        save(FIRST, bill("Rent"))
        state.selectedBudgetId = FIRST
        show()
        load(FIRST)
        finishSync(FIRST)
        repeat(3) {
            save(FIRST, bill("Rent"))
            load(FIRST)
        }
        awaitPosted(1)

        save(FIRST, bill("Rent"), bill("Gym"))
        load(FIRST)
        awaitPosted(2)
        composeTestRule.waitForIdle()

        assertEquals(listOf("Rent", "Gym"), posted.map { it.message.substringBefore(' ') })
    }

    @Test
    fun switchingFromAnEncryptedBudgetKeepsWhatTheOtherAlreadyAnnounced() = switching(from = vault, to = main)

    @Test
    fun switchingToALockedEncryptedBudgetKeepsWhatItAlreadyAnnounced() = switching(from = main, to = vault)

    private fun switching(
        from: TandemDatabase,
        to: TandemDatabase,
    ) {
        save(FIRST, bill("Rent"), database = from)
        save(SECOND, bill("Water"), database = to)
        runBlocking { store.putValue("internal:announced-bills:$SECOND", "Water@$tomorrow") }
        state.selectedBudgetId = FIRST
        show()
        load(FIRST, from)
        finishSync(FIRST)
        awaitPosted(1)

        finishSync(SECOND)
        select(SECOND)
        composeTestRule.waitForIdle()
        save(SECOND, bill("Water"), bill("Gym"), database = to)
        load(SECOND, to)
        awaitPosted(2)

        assertTrue(posted.last().message.startsWith("Gym is due soon"), posted.last().message)
    }

    private companion object {
        const val FIRST = "budget-first"
        const val SECOND = "budget-second"
    }
}
