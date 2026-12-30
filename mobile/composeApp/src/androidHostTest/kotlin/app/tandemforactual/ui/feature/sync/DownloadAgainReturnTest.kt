package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.fakeServer
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_recovery_download_again
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Downloading the open budget again brings the person back to it, not to the list of budgets. */
@RunWith(RobolectricTestRunner::class)
class DownloadAgainReturnTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()

    @Test
    fun theBudgetOpensAgainOnceItsFreshCopyIsHere() {
        val session = runBlocking { signedInSession() }
        var opened: BudgetCatalogItem? = null
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedBudget = "Household"
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterScreen(state, session, navigation, emptyList(), null, emptyList(), {}) { opened = it }
            }
        }

        composeTestRule.onNode(hasText("Download again") and hasClickAction()).performScrollTo().performClick()
        val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()
        composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(confirm).performClick()
        composeTestRule.awaitWithMainLooper { opened != null }

        assertEquals(BudgetCatalogItem("budget-1", "Household", false), opened)
        assertFalse("budget-1" in session.replacedBudgets)
    }

    private suspend fun signedInSession(): TandemMobileSession {
        val preferences = AppPreferencesStore(database)
        seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
        preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
        val session = TandemMobileSession(TandemApiClient(http = fakeServer(listOf("budget-1"))), database, { 1_000L })
        assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
        session.syncPresentation =
            SyncPresentationState(
                error = uiText(Res.string.session_sync_recovery_download_again),
                errorCode = "file_has_new_key",
                budgetId = "budget-1",
            )
        return session
    }
}
