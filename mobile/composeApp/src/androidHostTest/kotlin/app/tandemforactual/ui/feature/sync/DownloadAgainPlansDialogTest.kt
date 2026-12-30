package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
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
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SYNCED_BUDGET = "budget-1"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadAgainPlansDialogTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val state =
        AppState().apply {
            selectedBudgetId = SYNCED_BUDGET
            selectedBudget = "Household"
        }

    @Test
    fun theDialogNamesPlansThatAreNotSynced() {
        val session = signedInSession()
        runBlocking {
            PlanningStore(
                database.planningRecordDao(),
                SYNCED_BUDGET,
                { session.planning.keyring.cipherFor(SYNCED_BUDGET) },
                UnlockedWriteLock,
            ) { 1_000L }.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
        }
        openDialog(session)

        composeTestRule.onNode(hasText("Unsynced plans stay", substring = true)).assertExists()
    }

    @Test
    fun aBudgetGoneFromTheServerWithPlansPromisesNoDownload() {
        val session = signedInSession()
        val vault = databases.open()
        runBlocking {
            session.bindEncryptedBudgetDatabase(SYNCED_BUDGET, vault)
            PlanningStore(
                vault.planningRecordDao(),
                SYNCED_BUDGET,
                { session.planning.keyring.cipherFor(SYNCED_BUDGET) },
                UnlockedWriteLock,
            ) { 1_000L }.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
        }
        session.replacedBudgets.report(SYNCED_BUDGET, FILE_HAS_RESET_ERROR_CODE)
        show(session)

        composeTestRule.onNode(hasText("Reset sync state") and hasClickAction()).performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("This copy and its plans stay on this device.")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNode(hasText("downloads a fresh one", substring = true)).assertDoesNotExist()
    }

    private val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()

    private fun show(session: TandemMobileSession) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterScreen(state, session, navigation, emptyList(), null, emptyList(), {}) {}
            }
        }
    }

    private fun openDialog(session: TandemMobileSession) {
        session.syncPresentation =
            SyncPresentationState(
                error = uiText(Res.string.session_sync_recovery_download_again),
                errorCode = "file_has_new_key",
                budgetId = SYNCED_BUDGET,
            )
        show(session)
        composeTestRule.onNode(hasText("Download again") and hasClickAction()).performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun signedInSession(): TandemMobileSession =
        runBlocking {
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val client = TandemApiClient(http = fakeServer(listOf(SYNCED_BUDGET)))
            val session = databases.track(TandemMobileSession(client, database, { 1_000L }))
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
            session
        }
}
