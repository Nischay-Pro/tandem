package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeptChangesNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @After
    fun closeDatabase() = database.close()

    @Test
    fun choosingABudgetAfterAResetSaysWhereTheUnsentChangesAre() {
        val session = signedInSession(serverBudgetId = "budget-2")
        show { BudgetChooserScreen(AppState(), session, navigation, {}, {}, {}) }

        awaitNotice()
        awaitText(ROW_DETAIL)
        composeTestRule.onNodeWithText("Not downloaded").assertExists()
    }

    @Test
    fun switchingBudgetAfterAResetSaysWhereTheUnsentChangesAre() {
        val session = signedInSession(serverBudgetId = "budget-2")
        show { SwitchBudgetScreen(AppState(), session, navigation, {}, {}, {}) }

        awaitNotice()
        awaitText(ROW_DETAIL)
        composeTestRule.onNodeWithText("Not downloaded").assertExists()
    }

    @Test
    fun choosingABudgetSaysWhenASavedCopyLastSynced() {
        val session = signedInSession(serverBudgetId = "budget-2", withPendingWrite = false)
        show { BudgetChooserScreen(AppState(), session, navigation, {}, {}, {}) }

        awaitText(LAST_SYNCED)
        composeTestRule.onAllNodesWithText(LAST_SYNCED, substring = true).assertCountEquals(1)
    }

    @Test
    fun switchingBudgetSaysWhenASavedCopyLastSynced() {
        val session = signedInSession(serverBudgetId = "budget-2", withPendingWrite = false)
        show { SwitchBudgetScreen(AppState(), session, navigation, {}, {}, {}) }

        awaitText(LAST_SYNCED)
        composeTestRule.onAllNodesWithText(LAST_SYNCED, substring = true).assertCountEquals(1)
    }

    @Test
    fun aBudgetStillOnTheServerNeedsNoNotice() {
        val session = signedInSession(serverBudgetId = "budget-1")
        show { BudgetChooserScreen(AppState(), session, navigation, {}, {}, {}) }

        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText(NOTICE, substring = true).assertCountEquals(0)
    }

    private fun awaitNotice() = awaitText(NOTICE)

    private fun awaitText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun show(content: @Composable () -> Unit) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }

    private fun signedInSession(
        serverBudgetId: String,
        withPendingWrite: Boolean = true,
    ): TandemMobileSession =
        runBlocking {
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val credentials = memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL))
            TandemMobileSession(TandemApiClient(), database, { 1_000L }, credentials).also { session ->
                session.restoreStoredSession()
                session.budgets = listOf(BudgetCatalogItem(serverBudgetId, "Household fund", false))
                session.budgetCatalogLoaded = true
            }
        }

    private companion object {
        const val NOTICE = "Some of your changes didn’t finish syncing."
        const val ROW_DETAIL = "Needs review"
        const val LAST_SYNCED = "Synced just now"
    }
}
