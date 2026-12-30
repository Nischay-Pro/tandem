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
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.ChangedCopy
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.fakeServer
import app.tandemforactual.ui.core.session.firstOwner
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
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val OLD_BUDGET = "budget-1"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadAgainAfterResetTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val state =
        AppState().apply {
            selectedBudgetId = OLD_BUDGET
            selectedBudget = "Household"
        }
    private var opened: BudgetCatalogItem? = null

    @Test
    fun aBudgetEncryptedInActualIsOpenedUnderItsNewSyncGroup() {
        val encrypted = """{"fileId":"file-1","groupId":"budget-2","name":"Household","encryptKeyId":"key-1"}"""
        val session = signedInSession(encrypted, ChangedCopy(changes = 0))

        openDialog(session)
        composeTestRule.onNode(confirm).performClick()

        composeTestRule.awaitWithMainLooper { opened != null }
        assertEquals(BudgetCatalogItem("budget-2", "Household", true), opened)
    }

    private val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()

    private fun openDialog(session: TandemMobileSession) {
        session.syncPresentation =
            SyncPresentationState(
                error = uiText(Res.string.session_sync_recovery_download_again),
                errorCode = "file_has_new_key",
                budgetId = OLD_BUDGET,
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterScreen(state, session, navigation, emptyList(), null, emptyList(), {}) { opened = it }
            }
        }
        composeTestRule.onNode(hasText("Download again") and hasClickAction()).performScrollTo().performClick()
        composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun signedInSession(
        listed: String,
        files: ActualBudgetFiles,
    ): TandemMobileSession =
        runBlocking {
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val client = TandemApiClient(http = fakeServer(listOf(OLD_BUDGET), listed = listed), budgetFiles = files)
            val session = databases.track(TandemMobileSession(client, database, { 1_000L }))
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
            session
        }
}
