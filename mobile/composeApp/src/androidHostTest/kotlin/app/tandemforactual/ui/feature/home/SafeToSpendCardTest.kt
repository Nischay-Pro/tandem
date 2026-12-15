package app.tandemforactual.ui.feature.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.MonthStart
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

    private val calendar = MonthStart(1, previousWorkingDay = false)

    private fun month(
        food: Long,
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
                listOf(
                    LiveCategorySummary("food", "Food", 0, 0, food),
                    LiveCategorySummary("emergency", "Emergency fund", 0, 0, 2_500_000),
                ),
            ),
        ),
        totalBalanceMinor = food + 2_500_000,
    )

    @Test
    fun isActualsTotalBalanceSplitLikeTheWatchAndTheBudget() {
        val month = month(52_000)
        val figure = safeToSpend(month, "2026-12", "2026-12-06", tracking = false, calendar)
        val watch = dailyAllowance(2_552_000, "2026-12-06", calendar)
        val budget = stillToSpend(2_552_000, "2026-12-06", calendar)
        assertEquals(2_552_000L, month.totalBalanceMinor)
        assertEquals(SafeToSpend(2_552_000, watch.perDayMinor, watch.daysLeft), figure)
        assertEquals(SafeToSpend(budget.totalMinor, budget.perDayMinor, budget.daysLeft), figure)
        assertEquals(26, figure?.daysLeft)
        assertEquals(SafeToSpend(-3_000, -3_000, 1), safeToSpend(month(-2_503_000), "2026-12", "2026-12-31", tracking = false, calendar))
    }

    @Test
    fun daysToGoFollowTheMonthStart() {
        val figure = safeToSpend(month(52_000), "2026-12", "2026-12-06", tracking = false, MonthStart(25, previousWorkingDay = false))
        assertEquals(19, figure?.daysLeft)
    }

    @Test
    fun onlyTheCurrentMonthWithAPlanHasAFigure() {
        assertNull(safeToSpend(null, "2026-12", "2026-12-06", tracking = false, calendar))
        assertNull(safeToSpend(month(52_000), "2026-11", "2026-12-06", tracking = false, calendar))
        assertNull(safeToSpend(month(52_000).copy(totalBalanceMinor = null), "2026-12", "2026-12-06", tracking = false, calendar))
        assertNull(safeToSpend(month(-8_000, budgeted = 0), "2026-12", "2026-12-06", tracking = true, calendar))
        assertNull(safeToSpend(month(-8_000, budgeted = null), "2026-12", "2026-12-06", tracking = true, calendar))
        assertEquals(
            100_000,
            safeToSpend(month(100_000, budgeted = 90_000), "2026-12", "2026-12-06", tracking = true, calendar)?.perDayMinor,
        )
        assertEquals(0, safeToSpend(month(-2_500_000, budgeted = 0), "2026-12", "2026-12-06", tracking = false, calendar)?.perDayMinor)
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
