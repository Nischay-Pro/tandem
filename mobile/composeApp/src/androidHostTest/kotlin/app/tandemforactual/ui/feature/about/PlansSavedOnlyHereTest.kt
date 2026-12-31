package app.tandemforactual.ui.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.session.ChangedCopy
import app.tandemforactual.ui.core.session.PlansAtRisk
import app.tandemforactual.ui.core.session.SetAsideVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.refreshUnsentInCopy
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.PlansAtRiskDialog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val OLD_COPY_WARNING = "Home has an old copy on this device that Tandem can’t open. It’s deleted too."
private const val EARLIER_COPY_WARNING = "Home has an earlier copy that Download again set aside."
private const val DELETE_WARNING = "This budget has goals, debts or other plans saved only on this device"

private const val DELETE_CHANGES = "Some changes here may not have reached Actual yet"
private const val REMOVE_CHANGES = "Some changes may be saved only on this device"

@RunWith(RobolectricTestRunner::class)
class PlansSavedOnlyHereTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = sessionWith(null)
    private val oldCopySession = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }, budgetVault = SetAsideVault))
    private val state =
        AppState().apply {
            selectedBudgetId = "budget-1"
            selectedBudget = "Home"
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun sessionWith(copy: ActualBudgetFiles?) =
        databases.track(TandemMobileSession(TandemApiClient(budgetFiles = copy), database, { 1_000L }))

    private fun savePrivateGoal(budgetId: String) =
        runBlocking {
            PlanningStore(database.planningRecordDao(), budgetId, PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf(PRIVATE to JsonPrimitive(true))))
        }

    private fun show(content: @Composable () -> Unit) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }

    private fun awaitText(text: String) =
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun plansAtRisk(
        setAsideBudgetIds: Set<String> = emptySet(),
        earlierCopyBudgetIds: Set<String> = emptySet(),
    ) = PlansAtRisk(
        serverUrl = "https://new.example.test",
        plans = emptyList(),
        lockedBudgetIds = emptySet(),
        setAsideBudgetIds = setAsideBudgetIds,
        changedBudgetIds = emptySet(),
        earlierCopyBudgetIds = earlierCopyBudgetIds,
        lostBudgetIds = emptySet(),
        lostServerUrls = emptySet(),
        hiddenBudgetIds = emptySet(),
        losesHiddenChanges = false,
    )

    @Test
    fun anOldVaultAndAnEarlierCopyEachGetTheirOwnLine() {
        val atRisk = plansAtRisk(setAsideBudgetIds = setOf("budget-1"), earlierCopyBudgetIds = setOf("budget-1"))
        show { PlansAtRiskDialog(state, atRisk, onCancel = {}, onContinue = {}) }

        awaitText(OLD_COPY_WARNING)
        composeTestRule.onAllNodesWithText(EARLIER_COPY_WARNING, substring = true).assertCountEquals(1)
    }

    @Test
    fun removingABudgetFromTheDeviceNamesItsPrivatePlans() {
        savePrivateGoal("budget-1")
        show { LocalDataScreen(state, session, navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText("Not synced anywhere else: 1 goal")
    }

    @Test
    fun deletingABudgetFromTheServerSaysItsPlansGoToo() {
        savePrivateGoal("budget-1")
        show { DeleteFromServerCard(state, session, navigation) }

        composeTestRule.onNodeWithText("Delete from server").performClick()

        awaitText(DELETE_WARNING)
    }

    @Test
    fun aCopyTheServerReplacedOffersNoServerDeleteAndNoNewDownload() {
        session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)
        show { LocalDataScreen(state, session, navigation) }

        composeTestRule.onAllNodesWithText("Delete from server").assertCountEquals(0)
        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText("It can’t be downloaded again.")
    }

    @Test
    fun deletingABudgetWithoutPlansSaysNothingAboutThem() {
        savePrivateGoal("budget-2")
        show { DeleteFromServerCard(state, session, navigation) }

        composeTestRule.onNodeWithText("Delete from server").performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Home")

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Delete") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithText(DELETE_WARNING, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(DELETE_CHANGES, substring = true).assertCountEquals(0)
    }

    @Test
    fun aFailedDeleteFromTheServerStillReachesThePersonAfterTheDialogCloses() {
        show { DeleteFromServerCard(state, session, navigation) }
        composeTestRule.onNodeWithText("Delete from server").performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Home")
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Delete") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onAllNodes(hasText("Delete") and isEnabled()).onFirst().performClick()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
    }

    @Test
    fun aCopyThatCannotBeReadIsNotCountedAsNoPendingChanges() {
        val session = sessionWith(ChangedCopy(readable = false))
        runBlocking {
            session.budgetQueue.restoreBudgetReorderQueue()
            session.refreshUnsentInCopy(state.selectedBudgetId)
        }

        show { LocalDataScreen(state, session, navigation) }

        composeTestRule.onNodeWithText("Couldn’t read the changes on this device.").assertExists()
    }

    @Test
    fun removingABudgetWhoseCopyWasNotSentIsRefused() {
        show { LocalDataScreen(state, sessionWith(ChangedCopy()), navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText("Unsynced changes. Sync or resolve them before removing.")
        composeTestRule.onAllNodesWithText(REMOVE_CHANGES, substring = true).assertCountEquals(0)
    }

    @Test
    fun removingABudgetWhoseCopyCantTellSaysSo() {
        show { LocalDataScreen(state, sessionWith(ChangedCopy(exact = false)), navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText(REMOVE_CHANGES)
    }

    @Test
    fun removingABudgetMentionsACopySetAsideWithChanges() {
        show { LocalDataScreen(state, sessionWith(ChangedCopy(changes = 0, setAside = true)), navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText(EARLIER_COPY_WARNING)
        composeTestRule.onAllNodesWithText(REMOVE_CHANGES, substring = true).assertCountEquals(0)
    }

    @Test
    fun deletingABudgetFromTheServerMentionsChangesOtherDevicesNeverGot() {
        show { DeleteFromServerCard(state, sessionWith(ChangedCopy()), navigation) }

        composeTestRule.onNodeWithText("Delete from server").performClick()

        awaitText(DELETE_CHANGES)
    }

    @Test
    fun removingABudgetFromTheDeviceSaysItsOldCopyGoesToo() {
        show { LocalDataScreen(state, oldCopySession, navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText(OLD_COPY_WARNING)
    }

    @Test
    fun deletingABudgetFromTheServerSaysItsOldCopyGoesToo() {
        show { DeleteFromServerCard(state, oldCopySession, navigation) }

        composeTestRule.onNodeWithText("Delete from server").performClick()

        awaitText(OLD_COPY_WARNING)
    }

    @Test
    fun signingInSuggestsNoBackupWhenOnlyAnOldCopyIsLost() {
        val atRisk = plansAtRisk(setAsideBudgetIds = setOf("budget-1"))
        show { PlansAtRiskDialog(state, atRisk, onCancel = {}, onContinue = {}) }

        awaitText(OLD_COPY_WARNING)
        composeTestRule.onAllNodesWithText("back up each budget first", substring = true).assertCountEquals(0)
    }
}
