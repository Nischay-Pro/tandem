package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.fakeServer
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountsScreen
import app.tandemforactual.ui.feature.sync.SyncCenterScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_recovery_download_again
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What someone started keeps going, and still reports, after they leave the page that started it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SyncAndBankActionsOutliveTheirScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val release = CompletableDeferred<Unit>()

    @Volatile
    private var holding = false

    @Volatile
    private var held = false

    private var here by mutableStateOf(true)

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            selectedBudget = "Household"
        }

    @Test
    fun downloadingAgainStillOpensTheBudgetAfterLeavingSyncCenter() {
        val session = signedInSession()
        session.syncPresentation =
            SyncPresentationState(
                error = uiText(Res.string.session_sync_recovery_download_again),
                errorCode = "file_has_new_key",
                budgetId = BUDGET,
            )
        var opened: BudgetCatalogItem? = null
        show { SyncCenterScreen(state, session, navigation, emptyList(), null, emptyList(), {}) { opened = it } }

        composeTestRule.onNode(hasText("Download again") and hasClickAction()).performScrollTo().performClick()
        val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()
        composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        holding = true
        composeTestRule.onNode(confirm).performClick()
        leaveAndLetTheServerAnswer()

        composeTestRule.awaitWithMainLooper { opened != null }
        assertEquals(BudgetCatalogItem(BUDGET, "Household", false), opened)
    }

    @Test
    fun aBankSyncStillReportsItsFailureAfterLeavingAccounts() {
        // With no copy on the device the bank sync has to ask the server, which is held until the page is gone.
        val session = signedInSession(NoBudgetCopy)
        session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.ACCOUNTS, 1))
        show { AccountsScreen(state, navigation, emptyList(), null, session) }
        composeTestRule.waitForIdle()

        holding = true
        composeTestRule.onRoot().performTouchInput { swipeDown() }
        leaveAndLetTheServerAnswer()

        composeTestRule.awaitWithMainLooper { session.budgetActionMessage != null }
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) content()
            }
        }
    }

    private fun leaveAndLetTheServerAnswer() {
        composeTestRule.awaitWithMainLooper { held }
        composeTestRule.runOnUiThread { here = false }
        composeTestRule.waitForIdle()
        release.complete(Unit)
    }

    private fun signedInSession(files: ActualBudgetFiles? = null): TandemMobileSession =
        runBlocking {
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val server =
                fakeServer(
                    listOf(BUDGET),
                    before = {
                        if (holding) {
                            held = true
                            release.await()
                        }
                    },
                )
            val session = databases.track(TandemMobileSession(TandemApiClient(http = server, budgetFiles = files), database, { 1_000L }))
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
            session
        }

    private object NoBudgetCopy : ActualBudgetFiles {
        override fun open(budgetId: String): ActualDatabase? = null

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("The server has no budget to give")

        override fun remove(budgetId: String) = Unit

        override fun snapshot(
            budgetId: String,
            write: (path: String) -> Unit,
        ): ByteArray = ByteArray(0)

        override fun retire(
            budgetId: String,
            label: String,
        ) = Unit
    }
}
