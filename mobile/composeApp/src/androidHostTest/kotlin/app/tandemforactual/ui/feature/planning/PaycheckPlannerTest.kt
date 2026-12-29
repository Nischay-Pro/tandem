package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.DueBill
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PayPeriod
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PaycheckShare
import app.tandemforactual.data.planning.PlannedSchedule
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.fullWeekdayName
import app.tandemforactual.ui.core.format.shortWeekdayName
import app.tandemforactual.ui.core.format.weekdaysInLocaleOrder
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_error_amount
import app.tandemforactual.ui.generated.resources.paycheck_error_date
import app.tandemforactual.ui.generated.resources.paycheck_error_pay_days
import app.tandemforactual.ui.generated.resources.paycheck_error_schedule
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
class PaycheckPlannerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun schedule(
        id: String,
        amount: Long?,
        range: Pair<Long, Long>? = null,
        ruleId: String? = null,
    ) = LiveScheduleSummary(id, id.uppercase(), "2026-12-09", "\"2026-12-09\"", null, null, null, amount, range, "is", true, ruleId)

    private val rule =
        BudgetRecordEntity(
            "b",
            "rule",
            "rule-rent",
            """{"actions":[{"op":"set","field":"category","value":"housing"}]}""",
            "rev",
            null,
            false,
            false,
            "g",
            null,
            null,
            null,
            null,
            null,
            null,
        )

    @Test
    fun schedulesBringTheirRuleCategoryAndTheLargerEndOfARange() {
        val planned =
            plannedSchedules(
                listOf(
                    schedule("rent", -120_000, ruleId = "rule-rent"),
                    schedule("power", null, -9_000L to -6_000L),
                    schedule("pay", null, 200_000L to 240_000L),
                    schedule("vague", null),
                ),
                listOf(rule),
            )
        assertEquals(
            listOf(
                PlannedSchedule("rent", "RENT", "housing", -120_000, "2026-12-09", "\"2026-12-09\""),
                PlannedSchedule("power", "POWER", null, -9_000, "2026-12-09", "\"2026-12-09\""),
                PlannedSchedule("pay", "PAY", null, 240_000, "2026-12-09", "\"2026-12-09\""),
            ),
            planned,
        )
    }

    @Test
    fun weekdaysCoverTheWholeWeekWithMondayAsOne() {
        assertEquals((1..7).toSet(), weekdaysInLocaleOrder().toSet())
        assertEquals(7, weekdaysInLocaleOrder().size)
        assertEquals("Monday", fullWeekdayName(1))
        assertEquals("Sunday", fullWeekdayName(7))
        assertTrue(shortWeekdayName(5).startsWith("Fri"))
    }

    @Test
    fun twiceMonthlyPayAlwaysHasTwoDaysToEdit() {
        assertEquals(listOf(1, 15), twoPayDays(listOf(1, 15)))
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, twoPayDays(listOf(1)))
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, twoPayDays(emptyList()))
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, twoPayDays(null))
    }

    @Test
    fun paydaysNeedWhatTheirFrequencyUses() {
        assertNull(payScheduleProblem(PaySchedule(PayFrequency.WEEKLY, weekday = 5), amountTyped = false))
        assertEquals(Res.string.paycheck_error_date, payScheduleProblem(PaySchedule(PayFrequency.BIWEEKLY), amountTyped = false))
        assertEquals(Res.string.paycheck_error_schedule, payScheduleProblem(PaySchedule(PayFrequency.SCHEDULE), amountTyped = false))
        assertEquals(Res.string.paycheck_error_amount, payScheduleProblem(PaySchedule(PayFrequency.SEMIMONTHLY), amountTyped = true))
        assertNull(payScheduleProblem(PaySchedule(PayFrequency.IRREGULAR, takeHomeMinor = 150_000), amountTyped = true))
        assertNull(payScheduleProblem(PaySchedule(PayFrequency.MONTHLY, "2026-12-31"), amountTyped = false))
        assertEquals(
            Res.string.paycheck_error_pay_days,
            payScheduleProblem(PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(10, 10)), amountTyped = false),
        )
        assertNull(payScheduleProblem(PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(1, 15)), amountTyped = false))
    }

    @Test
    fun coverNowListsWhatsShortAndAssignsIt() {
        var assigned = false
        val rent = DueBill("rent", "Rent", "housing", "2026-12-09", 120_000)
        val period = PayPeriod("2026-12-05", "2026-12-11", listOf(PaycheckShare("housing", 20_000, listOf(rent))))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CoverNowCard(period, mapOf("housing" to "Housing"), { "$$it" }, CoverNowAction(5_000, 15_000, working = false), {}) {
                    assigned = true
                }
            }
        }

        composeTestRule.onNodeWithText("Housing").assertExists()
        composeTestRule.onNodeWithText("Rent, due ${shortDate("2026-12-09")}").assertExists()
        composeTestRule
            .onNodeWithText(
                "That’s $5000 more than you have to budget. Assigning covers the earliest bills first.",
            ).assertExists()
        composeTestRule.onNodeWithText("Assign $15000").performClick()
        assertTrue(assigned)
    }

    @Test
    fun laterPaychecksShowWhatToSetAsideAndWhatsLeft() {
        val periods =
            listOf(
                PayPeriod("2026-12-11", "2026-12-25", listOf(PaycheckShare("fun", 1_500, emptyList()))),
                PayPeriod("2026-12-25", "2027-01-08", emptyList()),
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    UpcomingPaychecksCard(periods, mapOf("fun" to "Fun"), 100_000, { HIDDEN_AMOUNT })
                    UpcomingPaychecksCard(emptyList(), emptyMap(), null, { "$$it" })
                    UncategorizedBillsNote(2)
                    UncategorizedBillsNote(0)
                    CoverNowCard(
                        PayPeriod("2026-12-05", "2026-12-11", emptyList()),
                        emptyMap(),
                        { "$$it" },
                        CoverNowAction(null, null, false),
                        {},
                    ) {}
                }
            }
        }

        composeTestRule.onNodeWithText("Paycheck on ${shortDate("2026-12-11")}").assertExists()
        composeTestRule.onNodeWithText("Fun\n$HIDDEN_AMOUNT left over").assertExists()
        composeTestRule.onNodeWithText("Nothing due\n$HIDDEN_AMOUNT left over").assertExists()
        composeTestRule.onNodeWithText("2 bills have no category, so they aren’t planned here.").assertExists()
        composeTestRule.onNodeWithText("Everything due before then is already covered.").assertExists()
    }

    @Test
    fun paydaysCardShowsTheNextPaydayAndExtraPaychecks() {
        var edited = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    PaydaysCard(PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11"), emptyList(), "2026-12-05") { edited = true }
                    PaydaysCard(PaySchedule(PayFrequency.SCHEDULE, scheduleId = "gone"), emptyList(), "2026-12-05", null)
                    PaydaysCard(PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(5, 20)), emptyList(), "2026-12-05", null)
                    PaydaysCard(PaySchedule(PayFrequency.SEMIMONTHLY), emptyList(), "2026-12-05", null)
                    PaydaysCard(PaySchedule(PayFrequency.WEEKLY, weekday = 1), emptyList(), "2026-12-05", null)
                }
            }
        }

        composeTestRule.onNodeWithText(shortDate("2026-12-11")).assertExists()
        composeTestRule.onNodeWithText("Every 2 weeks").assertExists()
        composeTestRule.onNodeWithText("Twice a month, on day 5 and day 20").assertExists()
        composeTestRule.onNodeWithText("Every week on Monday").assertExists()
        composeTestRule.onNodeWithText("Twice a month, on day 15 and the last day").assertExists()
        composeTestRule.onNodeWithText("The schedule your pay followed is gone. Choose your paydays again.").assertExists()
        composeTestRule.onNodeWithText("Planning the next 30 days from what you have now").assertExists()
        composeTestRule.onNodeWithText("Edit").performClick()
        assertTrue(edited)
    }
}
