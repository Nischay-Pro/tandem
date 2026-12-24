package app.tandemforactual.ui.core.session

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.design.rows.breakableAddress
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.BudgetRowStates
import app.tandemforactual.ui.feature.onboarding.SavedServerSections
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RemoveSavedServerDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun removingAServerFinishesAfterTheDialogCloses() {
        val rig = askToRemove(withPlans = false)
        composeTestRule.onAllNodesWithText(PLANS, substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithText("Remove").performClick()

        composeTestRule.onNodeWithText("Remove ${breakableAddress("second.example.test")}?").assertDoesNotExist()
        composeTestRule.waitUntil(5_000) { rig.session.savedServers.isEmpty() }
    }

    @Test
    fun plansSavedOnlyHereAreMentionedBeforeRemovingTheirServer() {
        askToRemove(withPlans = true)

        composeTestRule.onNodeWithText(PLANS, substring = true).assertExists()
    }

    @Test
    fun aCopyThatCantTellIsMentionedBeforeRemovingItsServer() {
        askToRemove(withPlans = false, copy = ChangedCopy(exact = false))

        composeTestRule.onNodeWithText("Some changes may be saved only on this device", substring = true).assertExists()
    }

    /**
     * Opens the dialog for the saved second server, whose budgets here have a private goal when [withPlans] and [copy] as
     * the device copy of `budget-1`.
     */
    private fun askToRemove(
        withPlans: Boolean,
        copy: ActualBudgetFiles? = null,
    ): SavedServerRig {
        val database = newDatabase()
        val rig = SavedServerRig(database, budgetFiles = copy)
        runBlocking {
            rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
            val owner =
                rig.session.savedServers
                    .single()
                    .owner
            if (copy != null) rig.preferences().claimBudgets(owner, listOf("budget-1"))
            if (withPlans) {
                PlanningStore(database.planningRecordDao(), "trip", PlanningCipher(PlanningCipher.newKey())) { 1L }
                    .put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf(PRIVATE to JsonPrimitive(true))))
                rig.preferences().claimBudgets(owner, listOf("trip"))
            }
        }
        assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SavedServerSections(rig.session, BudgetRowStates(emptyMap(), offline = false, nowEpochMs = 0L), opening = null) { _, _ -> }
            }
        }
        composeTestRule.onNodeWithText("Remove server").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Remove") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        return rig
    }

    private companion object {
        const val PLANS = "Its budgets have goals, debts or other plans saved only on this device"
    }
}
