package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.OccurrenceStatus
import app.tandemforactual.ui.core.state.ScheduledOccurrence
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduledOccurrencesCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<String>()
    private val routes = mutableListOf<AppRoute>()

    private val database =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private val repository = LocalBudgetRepository(database) { 1_000L }

    private val state = AppState().apply { selectedBudgetId = BUDGET_ID }

    private val rent =
        LiveScheduleSummary("rent", "Rent", MISSED_DATE, "\"$MISSED_DATE\"", "checking", "Checking", null, -1_000, null, "is", true)

    private val missedRent = ScheduledOccurrence(rent, MISSED_DATE, OccurrenceStatus.MISSED)

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    private fun showMissedRent() {
        runBlocking {
            repository.applyFullSnapshot(
                budgetId = BUDGET_ID,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        RemoteBudgetRecord(BUDGET_ID, "transaction", "txn-1", "revision-1", """{"id":"txn-1"}""", "generation-1"),
                    ),
            )
            AppPreferencesStore(database).putValue(
                "internal:budget-cache-owner-v1",
                """{"serverUrl":"https://old.example.test","principalId":"principal-old"}""",
            )
        }
        val navigation =
            AppNavigation(
                open = { routes.add(it) },
                openSchedule = { opened.add(it) },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ScheduledOccurrencesCard(state, session, navigation, listOf(missedRent))
            }
        }
        composeTestRule.onNodeWithText("Rent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Post now").assertExists()
    }

    private fun awaitQueued(): OutboxOperationEntity {
        composeTestRule.waitUntil(5_000) { runBlocking { repository.readScheduleActionQueue() }.isNotEmpty() }
        return runBlocking { repository.readScheduleActionQueue() }.single()
    }

    private fun awaitSheetClosed() {
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Post now")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun tappingAMissedPaymentOpensItsActionsWithoutLeavingTheAccount() {
        showMissedRent()

        assertTrue(opened.isEmpty())
        assertTrue(routes.isEmpty())
    }

    @Test
    fun postingFromTheSheetQueuesTheMissedDate() {
        showMissedRent()
        composeTestRule.onNodeWithText("Post now").performClick()

        val queued = awaitQueued()
        assertEquals("rent" to "post", queued.recordId to queued.action)
        val expected =
            Json
                .parseToJsonElement(queued.patchJson)
                .jsonObject["expectedNextDate"]
                ?.jsonPrimitive
                ?.content
        assertEquals(MISSED_DATE, expected)
        awaitSheetClosed()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun editingFromTheSheetOpensTheScheduleEditor() {
        showMissedRent()
        composeTestRule.onNodeWithText("Edit schedule").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("rent"), opened)
        assertEquals("rent", state.pendingScheduleEditId)
        awaitSheetClosed()
    }

    private companion object {
        const val BUDGET_ID = "budget-1"
        const val MISSED_DATE = "2000-01-15"
    }
}
