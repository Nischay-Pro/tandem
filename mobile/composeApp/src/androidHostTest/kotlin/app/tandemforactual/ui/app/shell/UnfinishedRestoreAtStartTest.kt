package app.tandemforactual.ui.app.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.HAS_COMPLETED_SYNC_ONBOARDING_KEY
import app.tandemforactual.ui.core.RESTORE_UNFINISHED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.state.AppRoute
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MESSAGE = "A restore didn’t finish. Restore the backup again."
private const val ACCOUNT = "Everyday checking"

@RunWith(RobolectricTestRunner::class)
class UnfinishedRestoreAtStartTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = databases.open()
    private val preferences = AppPreferencesStore(database)

    private fun note() = runBlocking { preferences.read()[RESTORE_UNFINISHED_KEY] }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun theMessageStaysWhileTheBudgetLoadsAndUntilItIsClosed() {
        runBlocking {
            LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot(
                budgetId = "home",
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        RemoteBudgetRecord(
                            budgetId = "home",
                            recordType = "account",
                            recordId = "checking",
                            revision = "r1",
                            bodyJson = """{"id":"checking","name":"$ACCOUNT"}""",
                            generation = "generation-1",
                        ),
                    ),
            )
            preferences.save(
                mapOf(
                    SELECTED_BUDGET_ID_KEY to "home",
                    SELECTED_BUDGET_KEY to "Home",
                    HAS_COMPLETED_SYNC_ONBOARDING_KEY to "true",
                    "permissionsReviewed" to "true",
                    "startPage" to AppRoute.ACCOUNTS.name,
                ),
            )
            preferences.putValue(RESTORE_UNFINISHED_KEY, "true")
        }

        composeTestRule.setContent { AppShell(testShellEnvironment(database)) }
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodesWithText(ACCOUNT, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Far longer than a timed notice lasts.
        composeTestRule.mainClock.advanceTimeBy(WAIT_MILLIS)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(MESSAGE).assertExists()
        assertNotNull(note())

        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()

        composeTestRule.waitUntil(WAIT_MILLIS) { note() == null }
        composeTestRule.onNodeWithText(MESSAGE).assertDoesNotExist()
        assertNull(note())
    }

    private companion object {
        const val WAIT_MILLIS = 30_000L
    }
}
