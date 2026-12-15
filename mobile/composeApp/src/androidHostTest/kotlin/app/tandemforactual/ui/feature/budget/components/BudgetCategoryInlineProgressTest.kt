package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetCategoryStyle
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class BudgetCategoryInlineProgressTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showCategories(
        style: BudgetCategoryStyle,
        fontScale: Float = 1f,
    ) {
        val state =
            AppState().apply {
                privacyModeEnabled = true
                budgetCategoryStyle = style
            }
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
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
        }
    }

    private fun progressNodes() =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.config }

    @Test
    fun rowsShowHowMuchOfEachCategoryIsUsedExceptWhenCompact() {
        showCategories(BudgetCategoryStyle.ROWS)

        val bars = progressNodes()
        assertEquals(
            listOf(ProgressBarRangeInfo(0.25f, 0f..1f), ProgressBarRangeInfo(1f, 0f..1f), ProgressBarRangeInfo(0.25f, 0f..1f)),
            bars.map { it[SemanticsProperties.ProgressBarRangeInfo] },
        )
        assertEquals(listOf(null, null, null), bars.map { it.getOrNull(SemanticsProperties.ContentDescription) })
    }

    @Test
    fun ringsShowEachCategoryAsAPercentAndStateEvenWhenCompact() {
        showCategories(BudgetCategoryStyle.RINGS)

        val rings = progressNodes()
        assertEquals(
            listOf(0.25f, 0.5f, 1f, 0.25f).map { ProgressBarRangeInfo(it, 0f..1f) },
            rings.map { it[SemanticsProperties.ProgressBarRangeInfo] },
        )
        assertEquals(
            listOf("25% spent", "50% spent", "120% spent, overspent", "25% of expected income received"),
            rings.map { it[SemanticsProperties.ContentDescription].single() },
        )
    }

    @Test
    fun ringsSayPastAHundredWhenOverAndNeverRoundUpToAHundred() {
        val state = AppState().apply { budgetCategoryStyle = BudgetCategoryStyle.RINGS }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(280.dp)) {
                    BudgetCategoryCard(state, LiveCategorySummary("rent", "Rent", 1_000_00, -996_00, 4_00), compact = false) {}
                    BudgetCategoryCard(
                        state,
                        LiveCategorySummary("bonus", "Bonus", 2_000_00, 3_000_00, 0),
                        compact = false,
                        words = budgetCategoryWords(isIncome = true, isTrackingBudget = true),
                    ) {}
                }
            }
        }

        val rings = progressNodes()
        val spoken = rings.map { it[SemanticsProperties.ContentDescription].single() }
        assertEquals(listOf("99% spent", "150% of expected income received"), spoken)
        val drawn = rings.map { it[SemanticsProperties.ProgressBarRangeInfo] }
        assertEquals(listOf(0.996f, 1f).map { ProgressBarRangeInfo(it, 0f..1f) }, drawn)
    }

    @Test
    fun cardsShowAFullProgressBarForEachCategoryWithPlannedMoney() {
        showCategories(BudgetCategoryStyle.CARDS)

        val bars = progressNodes()
        assertEquals(
            listOf(0.25f, 0.5f, 1f, 0.25f).map { ProgressBarRangeInfo(it, 0f..1f) },
            bars.map { it[SemanticsProperties.ProgressBarRangeInfo] },
        )
        assertEquals(List(bars.size) { null }, bars.map { it.getOrNull(SemanticsProperties.ContentDescription) })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun ringWrapsTheIconBesideTheTitleWhenTheAssignedAndSpentLineIsLong() {
        val state = AppState().apply { budgetCategoryStyle = BudgetCategoryStyle.RINGS }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(340.dp)) {
                    BudgetCategoryCard(state, LiveCategorySummary("rent", "Rent", 1_850_00, -1_850_00, 0), compact = false) {}
                }
            }
        }

        val ring = composeTestRule.onNodeWithContentDescription("100% spent", useUnmergedTree = true).getBoundsInRoot()
        val assigned = composeTestRule.onNodeWithText("Assigned", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(ring.top < assigned.bottom, "ring at ${ring.top} sits under the Assigned line ending at ${assigned.bottom}")
    }

    @Test
    fun ringsStayInTheRowAtTheLargestFontScale() {
        showCategories(BudgetCategoryStyle.RINGS, fontScale = 2f)

        composeTestRule.onNodeWithText("Dining").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("25% spent", useUnmergedTree = true).assertIsDisplayed()
    }
}
