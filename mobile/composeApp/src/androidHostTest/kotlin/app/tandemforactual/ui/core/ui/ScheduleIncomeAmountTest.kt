package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.insights.BillCalendarScreen
import app.tandemforactual.ui.feature.insights.cashFlowEvents
import app.tandemforactual.ui.feature.schedules.upcomingScheduleItems
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_schedules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduleIncomeAmountTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = platformTodayIsoDate()
    private val pay = schedule("pay", "Alex pay", 165_000)
    private val rent = schedule("rent", "Rent", -100_000)
    private val bonus = schedule("bonus", "Bonus", null, 20_000L to 50_000L)
    private val refund = schedule("refund", "Refund", null, -20_000L to 50_000L)
    private val state = AppState().apply { budgetDisplaySettings = USD }

    @Test
    fun theSchedulesScreenShowsIncomeWithAPlus() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val dateLabels = transactionDateLabels()
                LazyColumn { upcomingScheduleItems(state, session, listOf(pay, rent, bonus, refund), null, dateLabels) {} }
            }
        }

        composeTestRule.onNodeWithText("+$1,650.00").assertExists()
        composeTestRule.onNodeWithText("-$1,000.00").assertExists()
        composeTestRule.onNodeWithText("+$200.00 to +$500.00").assertExists()
        composeTestRule.onNodeWithText("-$200.00 to $500.00").assertExists()
    }

    @Test
    fun theBillCalendarShowsIncomeWithAPlus() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BillCalendarScreen(state, emptyList(), listOf(pay, rent, refund), BudgetCurrencyConverter(emptyMap(), "USD", emptyList()))
            }
        }

        composeTestRule.onNodeWithText("+$1,650.00").assertExists()
        composeTestRule.onNodeWithText("-$1,000.00").assertExists()
        composeTestRule.onNodeWithText("$150.00").assertExists()
    }

    @Test
    fun onlyARangeWhollyAboveZeroCountsAsIncome() {
        assertTrue(pay.bringsMoneyIn())
        assertFalse(rent.bringsMoneyIn())
        assertTrue(rent.bringsMoneyIn(-1))
        assertTrue(bonus.bringsMoneyIn())
        assertFalse(bonus.bringsMoneyIn(-1))
        assertFalse(refund.bringsMoneyIn())
        assertFalse(refund.bringsMoneyIn(-1))
        assertFalse(schedule("open", "Open", null).bringsMoneyIn())
        val flows = cashFlowEvents(listOf(pay, refund), emptyList(), today, today).associate { it.scheduleId to it.incoming }
        assertEquals(mapOf("pay" to true, "refund" to false), flows)
    }

    @Test
    fun incomeTakesThePositiveColourLikeActivity() {
        val colours = mutableListOf<Color>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val palette = tandemPalette
                colours.clear()
                colours +=
                    listOf(
                        amountColor(true),
                        amountColor(false),
                        palette.positive,
                        palette.text,
                    )
            }
        }
        composeTestRule.waitForIdle()

        val (income, bill, positive, text) = colours
        assertEquals(positive, income)
        assertEquals(text, bill)
    }

    @Test
    fun theSchedulesScreenIsTitledLikeItsMenuEntry() {
        assertEquals(Res.string.menu_schedules, AppRoute.SCHEDULES.title)
    }

    private fun schedule(
        id: String,
        name: String,
        amountMinor: Long?,
        range: Pair<Long, Long>? = null,
    ): LiveScheduleSummary {
        val op = if (range == null) "is" else "isbetween"
        return LiveScheduleSummary(id, name, today, "\"$today\"", null, null, null, amountMinor, range, op, true)
    }

    private companion object {
        val USD =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
    }
}
