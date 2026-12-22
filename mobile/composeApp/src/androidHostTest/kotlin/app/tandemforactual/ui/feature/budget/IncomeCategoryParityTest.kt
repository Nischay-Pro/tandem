package app.tandemforactual.ui.feature.budget

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.CategoryThisMonthSection
import app.tandemforactual.ui.feature.budget.components.acceptsTemplates
import app.tandemforactual.ui.feature.budget.components.offersRollover
import app.tandemforactual.ui.feature.budget.components.pinnedCategoryAmount
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import app.tandemforactual.ui.feature.home.topSpendingCategories
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IncomeCategoryParityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val salary = LiveCategorySummary("salary", "Salary", 586_000, 458_000, 128_000)
    private val refund = LiveCategorySummary("refunds", "Refunds", 0, -2_000, 2_000)
    private val rent = LiveCategorySummary("rent", "Rent", 200_000, -200_000, 0)
    private val income = LiveCategoryGroupSummary("income", "Income", listOf(salary, refund), isIncome = true)
    private val bills = LiveCategoryGroupSummary("bills", "Bills", listOf(rent))

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun onlyEnvelopeIncomeAndSpendingCategoriesRollOver() {
        assertFalse(offersRollover(isIncome = true, isTrackingBudget = true))
        assertTrue(offersRollover(isIncome = true, isTrackingBudget = false))
        assertTrue(offersRollover(isIncome = false, isTrackingBudget = true))
        assertTrue(offersRollover(isIncome = false, isTrackingBudget = false))
    }

    @Test
    fun incomeTakesTemplatesOnlyInATrackingBudget() {
        assertTrue(acceptsTemplates(isIncome = true, isTrackingBudget = true))
        assertFalse(acceptsTemplates(isIncome = true, isTrackingBudget = false))
        assertTrue(acceptsTemplates(isIncome = false, isTrackingBudget = true))
        assertTrue(acceptsTemplates(isIncome = false, isTrackingBudget = false))
    }

    @Test
    fun pinnedIncomeShowsWhatCameInAndSpendingItsBalance() {
        assertEquals(458_000, pinnedCategoryAmount(income, salary))
        assertEquals(0, pinnedCategoryAmount(bills, rent))
    }

    @Test
    fun homeTopSpendingLeavesIncomeOut() {
        val month = LiveBudgetMonthSummary(null, null, 0, 0, listOf(income, bills))

        assertEquals(listOf(rent), topSpendingCategories(month))
        assertTrue(topSpendingCategories(null).isEmpty())
    }

    private fun showThisMonth(
        isIncome: Boolean,
        isTrackingBudget: Boolean,
    ) {
        val state = AppState().apply { selectedBudgetId = "budget" }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val sheets = rememberCategoryDetailSheetState("budget", salary.id, "2026-12", income.id)
                CategoryThisMonthSection(
                    state,
                    navigation,
                    session,
                    salary,
                    sheets,
                    emptyList(),
                    isLiveBudget = true,
                    isTrackingBudget = isTrackingBudget,
                    scope = rememberCoroutineScope(),
                    isIncome = isIncome,
                )
            }
        }
    }

    @Test
    fun trackingIncomeShowsExpectedAndNoRolloverOrRemaining() {
        showThisMonth(isIncome = true, isTrackingBudget = true)

        composeTestRule.onNodeWithText("Expected").assertExists()
        composeTestRule.onAllNodesWithText("Roll the balance into next month").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Remaining").assertCountEquals(0)
    }

    @Test
    fun envelopeIncomeOffersHoldingForNextMonth() {
        showThisMonth(isIncome = true, isTrackingBudget = false)

        composeTestRule.onNodeWithText("Hold for next month").assertExists()
        composeTestRule.onAllNodesWithText("Assigned").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Available").assertCountEquals(0)
    }

    @Test
    fun trackingSpendingStillRollsOver() {
        showThisMonth(isIncome = false, isTrackingBudget = true)

        composeTestRule.onNodeWithText("Roll the balance into next month").assertExists()
        composeTestRule.onNodeWithText("Remaining").assertExists()
    }
}
