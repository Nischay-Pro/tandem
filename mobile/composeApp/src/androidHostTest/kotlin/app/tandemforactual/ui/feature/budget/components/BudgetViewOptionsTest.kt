package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetCategoryStyle
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BudgetViewOptionsTest {
    private fun category(
        balance: Long,
        activity: Long,
    ) = LiveCategorySummary("c", "Dining", assignedMinor = 5_000, activityMinor = activity, balanceMinor = balance)

    @Test
    fun onlySpendingCategoriesWithNothingLeftCountAsFullySpent() {
        val spending = group(isIncome = false)
        assertTrue(isFullySpent(spending, category(balance = 0, activity = -5_000)))
        assertFalse(isFullySpent(spending, category(balance = 0, activity = 0)))
        assertFalse(isFullySpent(spending, category(balance = -200, activity = -5_200)))
        assertFalse(isFullySpent(spending, category(balance = 1_000, activity = -4_000)))
        assertFalse(isFullySpent(group(isIncome = true), category(balance = 0, activity = 5_000)))
    }

    @Test
    fun categoriesFollowTheShownOrderAndCanHideFullySpentOnes() {
        val dining = LiveCategorySummary("a", "Dining", assignedMinor = 5_000, activityMinor = -5_000, balanceMinor = 0)
        val fuel = LiveCategorySummary("b", "Fuel", assignedMinor = 2_000, activityMinor = 0, balanceMinor = 2_000)
        val rent = LiveCategorySummary("c", "Rent", assignedMinor = 9_000, activityMinor = 0, balanceMinor = 9_000)
        val everyday = LiveCategoryGroupSummary("g", "Everyday", listOf(dining, fuel, rent), false)
        assertEquals(listOf(rent, dining, fuel), orderedBudgetCategories(everyday, listOf("c", "missing", "a"), hideSpent = false))
        assertEquals(listOf(rent, fuel), orderedBudgetCategories(everyday, listOf("c", "a"), hideSpent = true))
    }

    @Test
    fun viewOptionsAreKeptWithTheOtherSettings() {
        val state = AppState()
        assertEquals(Triple(false, true, true), Triple(state.budgetHideSpentCategories, state.budgetStatusColors, state.budgetGroupTotals))
        state.budgetHideSpentCategories = true
        state.budgetStatusColors = false
        state.budgetGroupTotals = false
        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        val saved = Triple(restored.budgetHideSpentCategories, restored.budgetStatusColors, restored.budgetGroupTotals)
        assertEquals(Triple(true, false, false), saved)
    }

    @Test
    fun categoryStyleIsKeptWithTheOtherSettingsAndAcrossRecreation() {
        assertEquals(BudgetCategoryStyle.ROWS, AppState().budgetCategoryStyle)
        BudgetCategoryStyle.entries.forEach { style ->
            val state = AppState().apply { budgetCategoryStyle = style }
            assertEquals(style, AppState().apply { restorePersistentSettings(state.persistentSettings()) }.budgetCategoryStyle)
            val recreated = AppState.Saver.restore(with(AppState.Saver) { SaverScope { true }.save(state) }!!)!!
            assertEquals(style, recreated.budgetCategoryStyle)
        }
        val unknown = AppState().apply { restorePersistentSettings(mapOf("budgetCategoryStyle" to "BARS")) }
        assertEquals(BudgetCategoryStyle.ROWS, unknown.budgetCategoryStyle)
    }

    private fun group(isIncome: Boolean) = LiveCategoryGroupSummary("g", "Everyday", emptyList(), isIncome)
}
