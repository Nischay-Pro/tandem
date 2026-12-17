package app.tandemforactual.ui.feature.home

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.RowLogos
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShoppingCart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeCardLayoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun navigation(selected: MutableList<AppRoute>) =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = { selected += it },
            back = {},
            backToList = {},
        )

    @Test
    fun spendingAtAGlanceRowsShowTheCategoryIconAndSayTheAmountIsSpent() {
        val asked = mutableListOf<String>()
        val categoryLeading: @Composable (String, String) -> RowLeading? = { id, _ ->
            asked += id
            RowLeading.Icon(Lucide.ShoppingCart)
        }
        val logos = RowLogos(payee = { null }, account = { null }, categoryLeading = categoryLeading)
        val categories =
            listOf(
                LiveCategorySummary("groceries", "Groceries", 200_000, -185_000, 15_000),
                LiveCategorySummary("dining", "Dining out", 10_000, -12_000, -2_000),
            )
        val month = LiveBudgetMonthSummary(0, 0, 0, 0, listOf(LiveCategoryGroupSummary("g", "Everyday", categories)))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalRowLogos provides logos) {
                    CategoryProgressCard(HomeModule.CATEGORY_PROGRESS, AppState(), navigation(mutableListOf()), month, null) {
                        Text(formatCurrency(it))
                    }
                }
            }
        }

        composeTestRule.onNodeWithText(formatCurrency(185_000), useUnmergedTree = true).assertExists()
        composeTestRule.onAllNodesWithText("Spent", useUnmergedTree = true).assertCountEquals(2)
        composeTestRule.onNodeWithText("Left ${formatCurrency(15_000)}", useUnmergedTree = true).assertExists()
        assertEquals(setOf("groceries", "dining"), asked.toSet())
    }

    @Test
    fun savingsGoalsSetUpCardHasTheSectionHeaderAboveItsButtonAndOpensANewGoal() {
        val editors = PlanningEditors()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HomeSetupCard(HomeModule.SAVINGS_GOALS, editors, navigation(mutableListOf()))
            }
        }

        val title = composeTestRule.onNodeWithText("Savings goals", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val detail =
            composeTestRule
                .onNodeWithText("Progress toward what you’re saving for", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val button = composeTestRule.onNodeWithText("Set up").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        assertTrue(title.bottom <= detail.top)
        assertTrue(detail.bottom < button.getUnclippedBoundsInRoot().top)

        button.performClick()

        assertTrue(editors.goalVisible)
        assertEquals(null, editors.goal)
    }

    @Test
    fun debtOverviewSetUpCardOpensAccounts() {
        val selected = mutableListOf<AppRoute>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HomeSetupCard(HomeModule.DEBT_OVERVIEW, PlanningEditors(), navigation(selected))
            }
        }

        composeTestRule.onNodeWithText("Debt overview", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Set up").performClick()

        assertEquals(listOf(AppRoute.ACCOUNTS), selected)
    }
}
