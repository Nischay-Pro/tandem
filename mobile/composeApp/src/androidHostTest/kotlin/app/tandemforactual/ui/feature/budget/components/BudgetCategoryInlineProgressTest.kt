package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetCategoryInlineProgressTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rowsShowHowMuchOfEachCategoryIsUsedExceptWhenCompact() {
        val state = AppState().apply { privacyModeEnabled = true }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(280.dp)) {
                    BudgetCategoryCard(state, LiveCategorySummary("dining", "Dining", 100_00, -25_00, 75_00), compact = false) {}
                    BudgetCategoryCard(state, LiveCategorySummary("coffee", "Coffee", 100_00, -50_00, 50_00), compact = true) {}
                    BudgetCategoryCard(state, LiveCategorySummary("fuel", "Fuel", 100_00, -120_00, -20_00), compact = false) {}
                    BudgetCategoryCard(
                        state,
                        LiveCategorySummary("salary", "Salary", 0, 2_000_00, 2_000_00),
                        compact = false,
                        words = budgetCategoryWords(isIncome = true, isTrackingBudget = false),
                    ) {}
                    BudgetCategoryCard(
                        state,
                        LiveCategorySummary("bonus", "Bonus", 2_000_00, 500_00, 0),
                        compact = false,
                        words = budgetCategoryWords(isIncome = true, isTrackingBudget = true),
                    ) {}
                }
            }
        }

        val bars =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .mapNotNull { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) }
        assertEquals(
            listOf(ProgressBarRangeInfo(0.25f, 0f..1f), ProgressBarRangeInfo(1f, 0f..1f), ProgressBarRangeInfo(0.25f, 0f..1f)),
            bars,
        )
    }
}
