package app.tandemforactual.ui.feature.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.counting.CountedMoney
import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.MonthNetWorth
import app.tandemforactual.ui.core.state.netWorthByMonth
import app.tandemforactual.ui.core.state.recentMonthIds
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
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
class NetWorthHomeCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val history =
        listOf(
            MonthNetWorth("2026-10", 90_000, 10_000),
            MonthNetWorth("2026-11", 100_000, 10_000),
            MonthNetWorth("2026-12", 112_000, 10_000),
        )

    @Test
    fun changeComparesWithLastMonthsClose() {
        assertEquals(12_000, netWorthMonthChange(history, 102_000))
        assertNull(netWorthMonthChange(history.takeLast(1), 102_000))
        assertEquals("+${formatCurrency(12_000, null)}", netWorthChangeText(12_000, null, hideAmounts = false))
        assertEquals(formatCurrency(-500, null), netWorthChangeText(-500, null, hideAmounts = false))
        assertEquals("•••", netWorthChangeText(12_000, null, hideAmounts = true))
    }

    @Test
    fun historyWalksTodaysBalancesBackToEachMonthsClose() {
        val accounts =
            listOf(
                LiveAccountSummary("bank", "Bank", 1_000, AccountKind.BANK, offBudget = false),
                LiveAccountSummary("card", "Card", -300, AccountKind.CREDIT_CARD, offBudget = false),
            )
        val days = listOf(AccountDayAggregate("bank", "2026-12-02", 400), AccountDayAggregate("card", "2026-11-20", -100))
        val converter = BudgetCurrencyConverter(emptyMap(), "USD", emptyList())
        val months = netWorthByMonth(days, accounts, recentMonthIds("2026-12-03", 3), "2026-12-03", converter)

        assertEquals(listOf("2026-10", "2026-11", "2026-12"), months.map(MonthNetWorth::monthId))
        assertEquals(listOf(400L, 300L, 700L), months.map(MonthNetWorth::netMinor))
        assertEquals(listOf("2025-11", "2025-12", "2026-01"), recentMonthIds("2026-01-15", 3))
        assertTrue(recentMonthIds("soon", 3).isEmpty())
    }

    @Test
    fun cardShowsTheTotalAndChangeAndOpensTheReport() {
        var opened = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NetWorthHomeCard(102_000, history, null, hideAmounts = false) { opened = true }
            }
        }

        composeTestRule.onNodeWithText("+${formatCurrency(12_000, null)} vs last month").assertExists()
        composeTestRule.onNodeWithText("Net worth").performClick()
        assertTrue(opened)
    }

    @Test
    fun hiddenAmountsMaskTheChange() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NetWorthHomeCard(102_000, history, null, hideAmounts = true) {}
            }
        }

        composeTestRule.onNodeWithText("••• vs last month").assertExists()
    }

    @Test
    fun aTotalMissingARateSaysWhatItLeavesOut() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NetWorthHomeCard(
                    102_000,
                    history,
                    null,
                    hideAmounts = false,
                    CountedMoney(102_000, mapOf("JPY" to 5L, "EUR" to 1L), true),
                ) {}
            }
        }

        composeTestRule.onNodeWithText("Leaves out EUR, JPY until you add a rate").assertExists()
    }
}
