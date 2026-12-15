package app.tandemforactual.ui.feature.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.stillToSpend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SafeToSpendCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val spending = setOf("food")

    private fun month(
        left: Long?,
        budgeted: Long? = -100_000,
    ) = LiveBudgetMonthSummary(
        null,
        null,
        budgeted,
        null,
        listOf(
            LiveCategoryGroupSummary(
                "g",
                "Living",
                listOfNotNull(
                    left?.let { LiveCategorySummary("food", "Food", 0, 0, it) },
                    LiveCategorySummary("emergency", "Emergency fund", 0, 0, 2_500_000),
                ),
            ),
        ),
        totalBalanceMinor = 2_500_000 + (left ?: 0),
    )

    @Test
    fun isTheBudgetsStillToSpendSplitLikeTheWatch() {
        val figure = safeToSpend(month(52_000), "2026-12", "2026-12-06", tracking = false, spending)
        val still = stillToSpend(month(52_000).groups, spending, "2026-12-06")
        val watch = dailyAllowance(52_000, "2026-12-06")
        assertEquals(SafeToSpend(still.totalMinor, still.perDayMinor, still.daysLeft), figure)
        assertEquals(SafeToSpend(52_000, watch.perDayMinor, watch.daysLeft), figure)
        assertEquals(2_000, figure?.perDayMinor)
        assertEquals(26, figure?.daysLeft)
        assertEquals(SafeToSpend(0, 0, 1), safeToSpend(month(-3_000), "2026-12", "2026-12-31", tracking = false, spending))
    }

    @Test
    fun onlyTheCurrentMonthWithAPlanHasAFigure() {
        assertNull(safeToSpend(null, "2026-12", "2026-12-06", tracking = false, spending))
        assertNull(safeToSpend(month(52_000), "2026-12", "2026-12-06", tracking = false, null))
        assertNull(safeToSpend(month(52_000), "2026-11", "2026-12-06", tracking = false, spending))
        assertNull(safeToSpend(month(-8_000, budgeted = 0), "2026-12", "2026-12-06", tracking = true, spending))
        assertNull(safeToSpend(month(-8_000, budgeted = null), "2026-12", "2026-12-06", tracking = true, spending))
        assertEquals(1_000, safeToSpend(month(26_000, budgeted = 90_000), "2026-12", "2026-12-06", tracking = true, spending)?.perDayMinor)
        assertEquals(0, safeToSpend(month(0, budgeted = 0), "2026-12", "2026-12-06", tracking = false, spending)?.perDayMinor)
    }

    @Test
    fun cardShowsTodaysAmountAndOpensTheBudget() {
        var opened = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HomeSafeToSpendCard(SafeToSpend(52_000, 2_000, 26), null, hideAmounts = false) { opened = true }
            }
        }

        composeTestRule.onNodeWithText(formatCurrency(2_000, null)).assertExists()
        composeTestRule.onNodeWithText("${formatCurrency(52_000, null)} left this month · 26 days to go").assertExists()
        composeTestRule.onNodeWithText("Safe to spend today").performClick()
        assertTrue(opened)
    }

    @Test
    fun overspendingAndHiddenAmountsChangeTheLine() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HomeSafeToSpendCard(SafeToSpend(-3_000, -3_000, 1), null, hideAmounts = false) {}
                HomeSafeToSpendCard(SafeToSpend(52_000, 2_000, 26), null, hideAmounts = true) {}
            }
        }

        composeTestRule.onNodeWithText("Over budget this month · 1 day to go").assertExists()
        composeTestRule.onNodeWithText("••• left this month · 26 days to go").assertExists()
        composeTestRule.onNodeWithText(formatCurrency(52_000, null)).assertDoesNotExist()
    }
}
