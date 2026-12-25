package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.rules.CategoryLearningCard
import app.tandemforactual.ui.feature.rules.PayeeLearningCard
import app.tandemforactual.ui.feature.rules.ReadAgainAfterSync
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryLearningCardsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val changes = mutableListOf<Boolean>()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    @Test
    fun theBudgetSwitchKeepsItsPlaceOffWhileActualHasNotAnswered() {
        show { CategoryLearningCard(null, failed = false, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(BUDGET_SWITCH).assertIsNotEnabled()
        composeTestRule.onNodeWithText("Checking Actual…").assertExists()
    }

    @Test
    fun aBudgetSwitchThatCouldNotBeReadSaysItNeedsAConnection() {
        show { CategoryLearningCard(null, failed = true, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText("Needs a connection to Actual.").assertExists()
    }

    @Test
    fun tappingTheBudgetSwitchSavesTheOtherValue() {
        show { CategoryLearningCard(true, failed = false, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(BUDGET_SWITCH).performClick()

        assertEquals(listOf(false), changes)
    }

    @Test
    fun aBudgetSwitchThatIsOffIsTurnedOn() {
        show { CategoryLearningCard(false, failed = false, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(BUDGET_SWITCH).performClick()

        assertEquals(listOf(true), changes)
    }

    @Test
    fun readOnlyModeOrAnEditInProgressLeavesTheBudgetSwitchAlone() {
        show { CategoryLearningCard(true, failed = false, enabled = false) { changes += it } }

        composeTestRule.onNodeWithText(BUDGET_SWITCH).assertIsNotEnabled()
        composeTestRule.onNodeWithText(BUDGET_SWITCH).performClick()

        assertEquals(emptyList(), changes)
    }

    @Test
    fun thePayeeSwitchKeepsItsPlaceOffWhileActualHasNotAnswered() {
        show { PayeeLearningCard(null, true, failed = false, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(PAYEE_SWITCH).assertIsNotEnabled()
    }

    @Test
    fun thePayeeSwitchWaitsWhileTheBudgetSwitchIsUnknown() {
        show { PayeeLearningCard(true, null, failed = true, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(PAYEE_SWITCH).assertIsNotEnabled()
        composeTestRule.onNodeWithText("Needs a connection to Actual.").assertExists()
    }

    @Test
    fun thePayeeSwitchIsLeftOutWhileTheBudgetSwitchIsOff() {
        show {
            PayeeLearningCard(true, false, failed = false, enabled = true) { changes += it }
        }

        composeTestRule.onNodeWithText(PAYEE_SWITCH).assertDoesNotExist()
    }

    @Test
    fun tappingThePayeeSwitchSavesTheOtherValue() {
        show { PayeeLearningCard(false, true, failed = false, enabled = true) { changes += it } }

        composeTestRule.onNodeWithText(PAYEE_SWITCH).performClick()

        assertEquals(listOf(true), changes)
    }

    @Test
    fun readOnlyModeLeavesThePayeeSwitchAlone() {
        show { PayeeLearningCard(true, true, failed = false, enabled = false) { changes += it } }

        composeTestRule.onNodeWithText(PAYEE_SWITCH).assertIsNotEnabled()
    }

    @Test
    fun aSwitchIsReadAgainEachTimeASyncFinishes() {
        var reads = 0
        var syncedAt by mutableStateOf<Long?>(null)
        show { ReadAgainAfterSync("budget-1", null, syncedAt) { reads++ } }
        composeTestRule.waitForIdle()
        assertEquals(1, reads)

        composeTestRule.runOnIdle { syncedAt = 1_000L }
        composeTestRule.waitForIdle()
        assertEquals(2, reads)
    }

    private companion object {
        const val BUDGET_SWITCH = "Learn categories from payees"
        const val PAYEE_SWITCH = "Learn this payee’s category"
    }
}
