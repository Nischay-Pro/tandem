package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CancelAlertsOnBudgetSwitchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val budget = mutableStateOf("")
    private var cancelled = 0

    private fun show() {
        composeTestRule.setContent { CancelAlertsOnBudgetSwitch(budget.value) { cancelled++ } }
        composeTestRule.waitForIdle()
    }

    private fun open(budgetId: String) {
        budget.value = budgetId
        composeTestRule.waitForIdle()
    }

    @Test
    fun openingTheFirstBudgetKeepsTheTray() {
        show()
        open("a")
        assertEquals(0, cancelled)
    }

    @Test
    fun switchingToAnotherBudgetClearsTheTray() {
        budget.value = "a"
        show()
        open("b")
        assertEquals(1, cancelled)
    }

    @Test
    fun closingTheBudgetClearsTheTrayOnce() {
        budget.value = "a"
        show()
        open("")
        open("")
        assertEquals(1, cancelled)
    }

    @Test
    fun staysOnTheSameBudgetKeepsTheTray() {
        budget.value = "a"
        show()
        open("a")
        assertEquals(0, cancelled)
    }
}
