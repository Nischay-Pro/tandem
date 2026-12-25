package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class BudgetSavedTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var budgetId = "household-budget"
    private var text = ""
    private var flag = false
    private var choice: String? = null
    private var seed = true

    private fun show(restoration: StateRestorationTester) {
        restoration.setContent {
            var typed by rememberBudgetText(budgetId, "note")
            var open by rememberBudgetFlag(budgetId, "open")
            var picked by rememberBudgetChoice(budgetId, "pick")
            if (seed && typed.isEmpty()) {
                typed = "Rent split"
                open = true
                picked = "checking"
            }
            text = typed
            flag = open
            choice = picked
        }
    }

    @Test
    fun valuesComeBackForTheirBudget() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.waitForIdle()
        seed = false

        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        assertEquals("Rent split", text)
        assertEquals(true, flag)
        assertEquals("checking", choice)
    }

    @Test
    fun valuesOfAnotherBudgetAreDropped() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.waitForIdle()
        seed = false

        budgetId = "holiday-budget"
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        assertEquals("", text)
        assertEquals(false, flag)
        assertNull(choice)
    }
}
