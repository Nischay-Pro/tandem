package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_last_month_less
import app.tandemforactual.ui.generated.resources.budget_last_month_more
import app.tandemforactual.ui.generated.resources.budget_last_month_same
import app.tandemforactual.ui.generated.resources.budget_last_month_spent
import app.tandemforactual.ui.generated.resources.budget_pace_left_per_day
import app.tandemforactual.ui.generated.resources.budget_pace_left_today
import app.tandemforactual.ui.generated.resources.budget_pace_more_than_available
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CategoryInsightsTest {
    private val format: (Long) -> String = { "$" + it / 100 }

    @Test
    fun carriedOverMoneyCountsTowardsWhatACategoryCanSpend() {
        val funds = categoryFundsMinor(balanceMinor = 150_00, activityMinor = -250_00)
        assertEquals(400_00L, funds)
        assertEquals(CategoryPaceStatus.ON_TRACK, categoryPace(funds, -250_00, 25, 30)?.status)
        assertEquals(150_00L, categoryPace(funds, -250_00, 25, 30)?.remainingMinor)
        assertEquals(CategoryPaceStatus.OVER, categoryPace(categoryFundsMinor(-10_00, -310_00), -310_00, 25, 30)?.status)
        assertEquals(0.625f, categoryProgress(balanceMinor = 150_00, activityMinor = -250_00))
    }

    @Test
    fun refundsOffsetSpendingInsteadOfAddingToIt() {
        assertEquals(0L, categorySpentMinor(40_00))
        assertEquals(60_00L, categorySpentMinor(-60_00))
        assertEquals(0f, categoryProgress(balanceMinor = 340_00, activityMinor = 40_00))
        assertEquals(1f, categoryProgress(balanceMinor = -20_00, activityMinor = -20_00))
        assertEquals(0f, categoryProgress(balanceMinor = 0, activityMinor = 0))
        assertEquals(1f, categoryProgress(balanceMinor = -50_00, activityMinor = -150_00))
        assertEquals(0L, categoryActivityShownMinor(40_00, isIncome = false))
        assertEquals(60_00L, categoryActivityShownMinor(-60_00, isIncome = false))
        assertEquals(40_00L, categoryActivityShownMinor(40_00, isIncome = true))
        assertEquals(40_00L, categoryActivityShownMinor(-40_00, isIncome = true))
    }

    @Test
    fun spokenPercentsAreUnclampedAndOnlyReachAHundredWhenReached() {
        assertEquals(120L, categorySpentPercent(balanceMinor = -20_00, activityMinor = -120_00))
        assertEquals(99L, categorySpentPercent(balanceMinor = 4_00, activityMinor = -996_00))
        assertEquals(100L, categorySpentPercent(balanceMinor = 0, activityMinor = -50_00))
        assertEquals(100L, categorySpentPercent(balanceMinor = -20_00, activityMinor = -20_00))
        assertEquals(0L, categorySpentPercent(balanceMinor = 0, activityMinor = 0))
        assertEquals(0L, categorySpentPercent(balanceMinor = 340_00, activityMinor = 40_00))
        assertEquals(150L, wholePercentOf(partMinor = 3_000_00, wholeMinor = 2_000_00))
        assertEquals(100L, wholePercentOf(partMinor = 10_00, wholeMinor = 0))
        assertEquals(0L, wholePercentOf(partMinor = -10_00, wholeMinor = 0))
        assertEquals(0L, wholePercentOf(partMinor = -10_00, wholeMinor = 2_000_00))
    }

    @Test
    fun incomeProgressMeasuresReceivedAgainstExpected() {
        assertEquals(0.25f, incomeProgress(receivedMinor = 500_00, expectedMinor = 2_000_00))
        assertEquals(1f, incomeProgress(receivedMinor = 2_500_00, expectedMinor = 2_000_00))
        assertEquals(1f, incomeProgress(receivedMinor = 10_00, expectedMinor = 0))
        assertEquals(0f, incomeProgress(receivedMinor = -10_00, expectedMinor = 0))
    }

    @Test
    fun paceComparesSpendingWithAnEvenSpread() {
        assertEquals(CategoryPace(CategoryPaceStatus.ON_TRACK, 40_00, 260_00, 15), categoryPace(300_00, -40_00, 15, 30))
        assertEquals(CategoryPaceStatus.ON_TRACK, categoryPace(300_00, -160_00, 15, 30)?.status)
        assertEquals(CategoryPaceStatus.AHEAD, categoryPace(300_00, -170_00, 15, 30)?.status)
        assertEquals(CategoryPaceStatus.OVER, categoryPace(300_00, -301_00, 15, 30)?.status)
        assertEquals(0L, categoryPace(300_00, 25_00, 15, 30)?.spentMinor)
        assertNull(categoryPace(0, -10_00, 15, 30))
        assertNull(categoryPace(300_00, -10_00, 31, 30))
        assertNull(categoryPace(300_00, -10_00, 0, 30))
    }

    @Test
    fun paceDetailSaysWhatIsLeft() {
        val onTrack = CategoryPace(CategoryPaceStatus.ON_TRACK, 40_00, 260_00, 15)
        val lastDay = CategoryPace(CategoryPaceStatus.ON_TRACK, 280_00, 20_00, 0)
        val over = CategoryPace(CategoryPaceStatus.OVER, 305_00, -5_00, 3)
        assertEquals(uiText(Res.string.budget_pace_left_per_day, "$260", "$16"), categoryPaceDetail(onTrack, format))
        assertEquals(uiText(Res.string.budget_pace_left_today, "$20"), categoryPaceDetail(lastDay, format))
        assertEquals(uiText(Res.string.budget_pace_more_than_available, "$5"), categoryPaceDetail(over, format))
    }

    @Test
    fun perDaySplitsOverTheSameDaysLeftAsTheBudget() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val pace = assertNotNull(budgetMonthPace(500_00, -100_00, "2026-12", "2026-12-21", payday))
        assertEquals(dailyAllowance(400_00, "2026-12-21", payday).daysLeft, pace.daysLeft + 1)
        assertEquals(uiText(Res.string.budget_pace_left_per_day, "$400", "$100"), categoryPaceDetail(pace, format))
        val calendar = MonthStart(1, previousWorkingDay = false)
        assertEquals(10, budgetMonthPace(500_00, -100_00, "2026-12", "2026-12-21", calendar)?.daysLeft)
        assertNull(budgetMonthPace(500_00, -100_00, "2026-11", "2026-12-21", payday))
        assertNull(budgetMonthPace(500_00, -100_00, "2027-01", "2026-12-21", payday))
        assertNull(budgetMonthPace(0, -100_00, "2026-12", "2026-12-21", payday))
    }

    @Test
    fun paceStatusStaysOnActualsCalendarMonth() {
        val tenth = MonthStart(10, previousWorkingDay = false)
        val after = assertNotNull(budgetMonthPace(310_00, -150_00, "2026-12", "2026-12-15", tenth))
        assertEquals(CategoryPaceStatus.ON_TRACK, after.status)
        assertEquals(25, after.daysLeft)
        val before = assertNotNull(budgetMonthPace(310_00, -100_00, "2026-12", "2026-12-05", tenth))
        assertEquals(CategoryPaceStatus.AHEAD, before.status)
        assertEquals(4, before.daysLeft)
        assertEquals(CategoryPaceStatus.ON_TRACK, budgetMonthPace(310_00, -50_00, "2026-12", "2026-12-05", tenth)?.status)
    }

    @Test
    fun perDayAmountRoundsToTheNearestCent() {
        val pace = CategoryPace(CategoryPaceStatus.ON_TRACK, 280_43, 1_445_32, 16)
        assertEquals(uiText(Res.string.budget_pace_left_per_day, "144532", "8502"), categoryPaceDetail(pace) { it.toString() })
    }

    @Test
    fun spendingIsReadFromTheMonthRecord() {
        val categories = """{"id":"food","spent":-12500},{"id":"rent","activity":-90000},{"id":"pay","spent":300000},{"id":"x"}"""
        val month = """{"categoryGroups":[{"categories":[$categories]}]}"""
        assertEquals(125_00L, categorySpendingInMonth(month, "food"))
        assertEquals(900_00L, categorySpendingInMonth(month, "rent"))
        assertEquals(0L, categorySpendingInMonth(month, "pay"))
        assertNull(categorySpendingInMonth(month, "x"))
        assertNull(categorySpendingInMonth(month, "missing"))
        assertNull(categorySpendingInMonth(null, "food"))
        assertNull(categorySpendingInMonth("oops", "food"))
    }

    @Test
    fun assignedIsReadFromTheMonthRecord() {
        val month = """{"categoryGroups":[{"categories":[{"id":"food","budgeted":30000},{"id":"rent","assigned":90000},{"id":"x"}]}]}"""
        assertEquals(300_00L, categoryAssignedInMonth(month, "food"))
        assertEquals(900_00L, categoryAssignedInMonth(month, "rent"))
        assertNull(categoryAssignedInMonth(month, "x"))
        assertNull(categoryAssignedInMonth(month, "missing"))
        assertNull(categoryAssignedInMonth(null, "food"))
    }

    @Test
    fun lastMonthComparesOnlyOnceThisMonthIsOver() {
        assertEquals(
            uiText(Res.string.budget_last_month_spent, "$100"),
            lastMonthSpendingDetail(100_00, 50_00, thisMonthComplete = false, format),
        )
        assertEquals(
            uiText(Res.string.budget_last_month_more, "$100", "$20"),
            lastMonthSpendingDetail(100_00, 120_00, thisMonthComplete = true, format),
        )
        assertEquals(
            uiText(Res.string.budget_last_month_less, "$100", "$30"),
            lastMonthSpendingDetail(100_00, 70_00, thisMonthComplete = true, format),
        )
        assertEquals(
            uiText(Res.string.budget_last_month_same, "$100"),
            lastMonthSpendingDetail(100_00, 100_00, thisMonthComplete = true, format),
        )
    }

    @Test
    fun monthHelpersHandleYearsAndLeapDays() {
        assertEquals("2026-10", previousMonthId("2026-11"))
        assertEquals("2025-12", previousMonthId("2026-01"))
        assertNull(previousMonthId("2026-13"))
        assertNull(previousMonthId("nope"))
        assertEquals(31, daysInMonth("2026-01"))
        assertEquals(30, daysInMonth("2026-11"))
        assertEquals(29, daysInMonth("2024-02"))
        assertEquals(28, daysInMonth("2100-02"))
        assertEquals(29, daysInMonth("2000-02"))
        assertNull(daysInMonth("2026-00"))
        assertNull(daysInMonth("x-02"))
    }
}
