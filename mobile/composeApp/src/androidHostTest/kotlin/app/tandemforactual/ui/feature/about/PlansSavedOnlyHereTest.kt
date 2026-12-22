package app.tandemforactual.ui.feature.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.PlansAtRisk
import app.tandemforactual.ui.core.session.SetAsideVault
import app.tandemforactual.ui.core.session.TandemMobileSession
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
private const val DELETE_WARNING = "This budget has goals, debts or other plans saved only on this device"

@RunWith(RobolectricTestRunner::class)
class PlansSavedOnlyHereTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val oldCopySession = TandemMobileSession(TandemApiClient(), database, { 1_000L }, budgetVault = SetAsideVault)
    private val state =
        AppState().apply {
            selectedBudgetId = "budget-1"
            selectedBudget = "Home"
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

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

    @Test
    fun removingABudgetFromTheDeviceNamesItsPrivatePlans() {
        savePrivateGoal("budget-1")
        show { LocalDataScreen(state, session, navigation) }

        composeTestRule.onNodeWithText("Remove from this device").performScrollTo().performClick()

        awaitText("1 goal haven’t synced anywhere else")
    }

    @Test
    fun deletingABudgetFromTheServerSaysItsPlansGoToo() {
        savePrivateGoal("budget-1")
        show { DeleteFromServerCard(state, session, navigation) }

        composeTestRule.onNodeWithText("Delete from server").performClick()

        awaitText(DELETE_WARNING)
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
        val atRisk = PlansAtRisk("https://new.example.test", emptyList(), emptySet(), setOf("budget-1"), emptySet())
        show { PlansAtRiskDialog(state, atRisk, onCancel = {}, onContinue = {}) }

        awaitText(OLD_COPY_WARNING)
        composeTestRule.onAllNodesWithText("back up each budget first", substring = true).assertCountEquals(0)
    }
}
