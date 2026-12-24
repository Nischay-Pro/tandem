package app.tandemforactual.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.trackingMonthFigures
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.feature.budget.BudgetPreferencesScreen
import app.tandemforactual.ui.feature.budget.categoryHero
import app.tandemforactual.ui.feature.budget.components.TrackingMonthSummaryCard
import app.tandemforactual.ui.feature.budget.components.budgetBalanceWord
import app.tandemforactual.ui.feature.budget.components.budgetCategoryWords
import app.tandemforactual.ui.feature.budget.components.budgetGroupHeadingAmount
import app.tandemforactual.ui.feature.budget.components.categoryGroupHero
import app.tandemforactual.ui.feature.budget.components.categoryPlanTitle
import app.tandemforactual.ui.feature.budget.components.categoryRowSummary
import app.tandemforactual.ui.feature.budget.components.savedAgainstPlanLabel
import app.tandemforactual.ui.feature.budget.components.savedLabel
import app.tandemforactual.ui.feature.budget.components.savingsProjected
import app.tandemforactual.ui.feature.home.BudgetSummaryCard
import app.tandemforactual.ui.feature.home.homeBudgetFigure
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount_budgeted
import app.tandemforactual.ui.generated.resources.budget_amount_expected
import app.tandemforactual.ui.generated.resources.budget_amount_remaining
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_equation_saved
import app.tandemforactual.ui.generated.resources.budget_heading_budgeted
import app.tandemforactual.ui.generated.resources.budget_heading_expected
import app.tandemforactual.ui.generated.resources.budget_hero_budgeted_this_month
import app.tandemforactual.ui.generated.resources.budget_hero_received_this_month
import app.tandemforactual.ui.generated.resources.budget_overspent
import app.tandemforactual.ui.generated.resources.budget_plan_ahead
import app.tandemforactual.ui.generated.resources.budget_plan_behind
import app.tandemforactual.ui.generated.resources.budget_plan_on_plan
import app.tandemforactual.ui.generated.resources.budget_row_received_of_expected
import app.tandemforactual.ui.generated.resources.budget_row_spent_remaining
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.budget_word_assigned
import app.tandemforactual.ui.generated.resources.budget_word_expected
import app.tandemforactual.ui.generated.resources.budget_word_received
import app.tandemforactual.ui.generated.resources.budget_word_remaining
import app.tandemforactual.ui.generated.resources.home_saved
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrackingBudgetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val salary = LiveCategorySummary("salary", "Salary", 500_000, 450_000, 50_000)
    private val rent = LiveCategorySummary("rent", "Rent", 200_000, -200_000, 0)
    private val food = LiveCategorySummary("food", "Food", 50_000, -65_000, -15_000)
    private val income = LiveCategoryGroupSummary("income", "Income", listOf(salary), isIncome = true)
    private val living = LiveCategoryGroupSummary("living", "Living", listOf(rent, food))
    private val format: (Long) -> String = { "$it" }

    private fun trackingState() =
        AppState().apply {
            selectedBudgetId = "budget"
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, null, false, null, false, budgetType = "tracking")
        }

    @Test
    fun monthFiguresFollowActualsTrackingSummary() {
        val figures = trackingMonthFigures(listOf(income, living), null)

        assertEquals(500_000, figures.expectedIncomeMinor)
        assertEquals(450_000, figures.receivedIncomeMinor)
        assertEquals(250_000, figures.budgetedMinor)
        assertEquals(265_000, figures.spentMinor)
        assertEquals(250_000, figures.plannedSavingsMinor)
        assertEquals(185_000, figures.savedMinor)
        assertEquals(-65_000, figures.savedAgainstPlanMinor)
        assertEquals(1, figures.overspentCategories)
        assertEquals(15_000, figures.overspentMinor)
        assertEquals(Res.string.budget_equation_saved, savedLabel(figures))
        assertEquals(uiText(Res.string.budget_plan_behind, "250000", "65000"), savedAgainstPlanLabel(figures, format))
        val windfall = income.copy(categories = listOf(salary.copy(assignedMinor = 0, activityMinor = 10)))
        assertEquals(
            uiText(Res.string.budget_plan_ahead, "0", "10"),
            savedAgainstPlanLabel(trackingMonthFigures(listOf(windfall), null), format),
        )
        assertEquals(uiText(Res.string.budget_plan_on_plan, "0"), savedAgainstPlanLabel(trackingMonthFigures(emptyList(), null), format))
        assertEquals(Res.string.budget_overspent, savedLabel(trackingMonthFigures(listOf(living), null)))
    }

    @Test
    fun receivedBudgetedAndSpentComeFromTheSheetTotalsWhichLeaveOutHiddenCategories() {
        val month =
            LiveBudgetMonthSummary(
                toBudgetMinor = null,
                incomeAvailableMinor = null,
                totalBudgetedMinor = 240_000,
                totalSpentMinor = -260_000,
                groups = listOf(income, living),
                totalIncomeMinor = 470_000,
            )

        val figures = trackingMonthFigures(month.groups, month)

        assertEquals(500_000, figures.expectedIncomeMinor)
        assertEquals(470_000, figures.receivedIncomeMinor)
        assertEquals(240_000, figures.budgetedMinor)
        assertEquals(260_000, figures.spentMinor)
        assertEquals(210_000, figures.savedMinor)
        assertEquals(1, figures.overspentCategories)
    }

    @Test
    fun wordingFollowsTheBudgetTypeAndCategoryKind() {
        assertEquals(Res.string.budget_equation_budgeted, budgetCategoryWords(isIncome = false, isTrackingBudget = true).plan)
        assertEquals(Res.string.budget_row_spent_remaining, budgetCategoryWords(isIncome = false, isTrackingBudget = true).spentSummary)
        assertEquals(Res.string.budget_word_assigned, budgetCategoryWords(isIncome = false, isTrackingBudget = false).plan)
        assertEquals(Res.string.budget_word_expected, budgetCategoryWords(isIncome = true, isTrackingBudget = true).plan)
        assertNull(budgetCategoryWords(isIncome = true, isTrackingBudget = false).plan)
        assertEquals(Res.string.budget_word_received, budgetBalanceWord(isIncome = true, isTrackingBudget = true))
        assertEquals(Res.string.budget_word_remaining, budgetBalanceWord(isIncome = false, isTrackingBudget = true))
        assertEquals(Res.string.budget_equation_available, budgetBalanceWord(isIncome = false, isTrackingBudget = false))
        assertEquals(500_000L to Res.string.budget_heading_expected, budgetGroupHeadingAmount(income, isTrackingBudget = true))
        assertNull(budgetGroupHeadingAmount(income, isTrackingBudget = false))
        assertEquals(250_000L to Res.string.budget_heading_budgeted, budgetGroupHeadingAmount(living, isTrackingBudget = true))
        assertEquals(Res.string.budget_word_expected, categoryPlanTitle(isIncome = true, isTrackingBudget = true))
        assertNull(categoryPlanTitle(isIncome = true, isTrackingBudget = false))
        assertEquals(Res.string.budget_equation_budgeted, categoryPlanTitle(isIncome = false, isTrackingBudget = true))
        assertEquals(
            uiText(Res.string.budget_row_received_of_expected, "450000", "500000"),
            categoryRowSummary(salary, budgetCategoryWords(isIncome = true, isTrackingBudget = true), format),
        )
        assertEquals(
            uiText(Res.string.budget_row_spent_remaining, "65000", "-15000"),
            categoryRowSummary(food, budgetCategoryWords(isIncome = false, isTrackingBudget = true), format),
        )
        assertEquals(
            uiText(Res.string.budget_row_spent_remaining, "0", "52000"),
            categoryRowSummary(food.copy(activityMinor = 2_000, balanceMinor = 52_000), budgetCategoryWords(false, true), format),
        )
        assertEquals(
            Triple(Res.string.budget_hero_received_this_month, 450_000L, uiText(Res.string.budget_amount_expected, "500000")),
            categoryGroupHero(income, true, format),
        )
        assertEquals(
            Triple(Res.string.budget_hero_budgeted_this_month, 250_000L, uiText(Res.string.budget_amount_remaining, "-15000")),
            categoryGroupHero(living, true, format),
        )
        assertEquals(
            Triple(Res.string.budget_word_remaining, -15_000L, uiText(Res.string.budget_amount_budgeted, "50000")),
            categoryHero(food, false, true, format),
        )
        assertEquals(
            Triple(Res.string.budget_word_received, 450_000L, uiText(Res.string.budget_amount_expected, "500000")),
            categoryHero(salary, true, true, format),
        )
    }

    @Test
    fun homeShowsSavingsForTrackingBudgets() {
        val month = LiveBudgetMonthSummary(null, null, 250_000, -265_000, listOf(income, living))

        assertEquals(Res.string.home_saved to 185_000L, homeBudgetFigure(isTrackingBudget = true, month))
        assertEquals(Res.string.budget_to_budget to 0L, homeBudgetFigure(isTrackingBudget = false, month))
        assertTrue(trackingState().isTrackingBudget)
        assertFalse(AppState().isTrackingBudget)
    }

    @Test
    fun savingsAreProjectedFromTheCurrentMonthOnAsActualShowsThem() {
        assertFalse(savingsProjected("2026-11", "2026-12-21"))
        assertTrue(savingsProjected("2026-12", "2026-12-21"))
        assertTrue(savingsProjected("2027-01", "2026-12-21"))

        val state = trackingState().apply { selectedMonthId = "2020-01" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TrackingMonthSummaryCard(state, "summary", listOf(income, living), BillsStillDue(0, 0), null, 16.dp)
            }
        }

        composeTestRule.onNodeWithText("Saved").assertExists()
        composeTestRule.onAllNodesWithText("Projected savings").assertCountEquals(0)
    }

    @Test
    fun summaryCardShowsIncomeSpendingAndSavingsWithoutEnvelopeWords() {
        val state = trackingState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TrackingMonthSummaryCard(state, "summary", listOf(income, living), BillsStillDue(0, 0), null, 16.dp)
            }
        }

        composeTestRule.onNodeWithText("Income").assertExists()
        composeTestRule.onNodeWithText("Spending").assertExists()
        composeTestRule.onNodeWithText("Saved").assertExists()
        composeTestRule.onNodeWithText("Projected savings").assertExists()
        composeTestRule.onNodeWithText("Over budget").assertExists()
        composeTestRule.onNodeWithText("1 category").assertExists()
        composeTestRule.onAllNodesWithText("To budget").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Hold for next month").assertCountEquals(0)
    }

    @Test
    fun trackingPreferencesOfferRolloverAndAConfirmedSwitch() {
        val state = trackingState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetPreferencesScreen(state, TandemMobileSession(TandemApiClient(), null, { 0L }))
            }
        }

        composeTestRule.onNodeWithText("Roll the balance into next month").assertExists()
        composeTestRule.onNodeWithText("Per category").assertExists()
        composeTestRule.onAllNodesWithText("Read-only").assertCountEquals(0)
        composeTestRule.onNodeWithText("Envelope").performClick()
        composeTestRule.onNodeWithText("Switch to envelope?").assertExists()
        composeTestRule.onNodeWithText("Income is assigned to categories again", substring = true).assertExists()
        composeTestRule.onNodeWithText("Keep tracking").performClick()
        composeTestRule.onAllNodesWithText("Switch to envelope?").assertCountEquals(0)
        composeTestRule.onNodeWithText("Retirement accounts").performScrollTo().assertExists()
    }

    private fun showHomeCard(state: AppState) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetSummaryCard(HomeModule.BUDGET_SUMMARY, state, navigation, null) { BasicText("$it") }
            }
        }
    }

    @Test
    fun theHomeCardOfATrackingBudgetDoesNotTalkAboutWhatIsLeftToBudget() {
        showHomeCard(trackingState())

        composeTestRule.onAllNodesWithText("What\u2019s left to budget this month").assertCountEquals(0)
        composeTestRule.onNodeWithText("Income minus spending this month").assertExists()
    }

    @Test
    fun theHomeCardOfAnEnvelopeBudgetStillSaysWhatIsLeftToBudget() {
        showHomeCard(AppState())

        composeTestRule.onNodeWithText("What\u2019s left to budget this month").assertExists()
    }
}
