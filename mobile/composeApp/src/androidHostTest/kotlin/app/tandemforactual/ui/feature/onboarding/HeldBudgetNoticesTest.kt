package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.session.ANA
import app.tandemforactual.ui.core.session.BEN
import app.tandemforactual.ui.core.session.HeldBudget
import app.tandemforactual.ui.core.session.PeopleRig
import app.tandemforactual.ui.core.session.anyone
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeldBudgetNoticesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val rig = PeopleRig()

    @Test
    fun onlyABudgetNobodyIsNamedForCanBeTakenOver() {
        rig.server.access = mapOf("budget-1" to setOf(ANA, BEN))
        runBlocking {
            rig.saveBudget(anyone, withPendingWrite = true)
            rig.signIn(BEN)
        }
        val theirs = HeldBudget(BudgetCatalogItem("budget-2", "Trip", isEncrypted = false), ownerUnknown = false)
        rig.session.heldBudgets += theirs
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeldBudgetNotices(rig.session)
            }
        }

        composeTestRule.onNodeWithText("“Trip” is saved on this device under another sign-in", substring = true).assertExists()
        composeTestRule.onAllNodesWithText("It was me").assertCountEquals(1)
        composeTestRule.onNodeWithText("It was me").performClick()
        composeTestRule.onNodeWithText("retirement and other plans saved only on this device", substring = true).assertExists()
        composeTestRule.onNodeWithText("Yes, it was me").performClick()

        composeTestRule.waitUntil(5_000) { rig.session.heldBudgets.isEmpty() }
        assertEquals(listOf("budget-1"), rig.session.budgets.map { it.budgetId })
    }
}
