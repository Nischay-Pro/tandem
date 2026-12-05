package app.tandemforactual.data.planning

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BalanceProjectionTest {
    private fun tx(
        date: String?,
        amount: Long?,
        account: String? = "checking",
        category: String? = "food",
        parent: Boolean = false,
    ) = SearchableBudgetTransaction("id", date, account, category, null, amount, null, null, null, null, null, null, parent)

    @Test
    fun horizonsAndStepsKeepLongChartsLight() {
        assertEquals(91, BalanceProjections.daysIn(3))
        assertEquals(730, BalanceProjections.daysIn(24))
        assertEquals(1, BalanceProjections.stepFor(91))
        assertEquals(6, BalanceProjections.stepFor(730))
    }

    @Test
    fun monthlyNetsCountFullMonthsSinceTheFirstTransaction() {
        val records =
            listOf(
                tx("2026-09-03", 300_000, category = "salary"),
                tx("2026-09-10", -120_000),
                tx("2026-10-02", 300_000, category = "salary"),
                tx("2026-10-12", -200_000),
                tx("2026-10-13", -50_000, account = "euro"),
                tx("2026-10-14", -70_000, account = "yen"),
                tx("2026-10-15", -999_000, account = "brokerage"),
                tx("2026-10-16", 500_000, category = "starting"),
                tx("2026-10-17", -1_000, parent = true),
                tx("2026-10-18", null),
                tx(null, -1_000),
                tx("2026-10", -1_000),
                tx("2026-11-20", -40_000),
                tx("2026-12-01", -10_000),
            )
        val nets =
            BalanceProjections.monthlyNets(
                records,
                setOf("checking", "euro", "yen"),
                setOf("starting"),
                "2026-12-05",
                6,
            ) { account, amount ->
                when (account) {
                    "euro" -> amount * 2
                    "yen" -> null
                    else -> amount
                }
            }
        assertEquals(listOf(180_000L, 0L, -40_000L), nets)
        assertEquals(emptyList(), BalanceProjections.monthlyNets(emptyList(), setOf("checking"), emptySet(), "2026-12-05", 6) { _, a -> a })
    }

    @Test
    fun unscheduledFlowIsWhatSchedulesLeaveOverAndHowMuchItVaries() {
        assertEquals(UnscheduledFlow(0, 0, 0), BalanceProjections.unscheduled(emptyList(), 50_000))
        assertEquals(UnscheduledFlow(-30_000, 0, 1), BalanceProjections.unscheduled(listOf(20_000), 50_000))
        assertEquals(UnscheduledFlow(-20_000, 20_000, 3), BalanceProjections.unscheduled(listOf(10_000, 30_000, 50_000), 50_000))
    }

    @Test
    fun projectsScheduledAmountsWithTheAverageAndAWideningRange() {
        val flow = UnscheduledFlow(-30_437, 10_000, 4)
        val projection =
            BalanceProjections.project(100_000, "2026-12-05", 91, listOf("2026-12-10" to -150_000L, "2027-01-01" to 300_000L), flow)
        assertEquals((0..91).toList(), projection.days)
        assertEquals(100_000, projection.expected.first())
        assertEquals(projection.expected.first(), projection.optimistic.first())
        assertEquals(-50_000L - 5_000, projection.expected[5])
        assertEquals(ProjectedLow(-76_000, "2026-12-31"), projection.expectedLow)
        assertTrue(projection.pessimisticLow.minor < projection.expectedLow.minor)
        val last = projection.days.lastIndex
        assertEquals(projection.optimistic[last] - projection.expected[last], projection.expected[last] - projection.pessimistic[last])
        assertTrue(projection.optimistic[last] - projection.expected[last] > projection.optimistic[30] - projection.expected[30])
    }

    @Test
    fun longHorizonsAreSampledButKeepTheLastDayAndTheTrueLowPoint() {
        val projection =
            BalanceProjections.project(
                10_000,
                "2026-12-05",
                730,
                listOf("2026-12-08" to -20_000L, "2026-12-09" to 20_000L),
                UnscheduledFlow(0, 0, 0),
            )
        assertEquals(0, projection.days.first())
        assertEquals(6, projection.days[1])
        assertEquals(730, projection.days.last())
        assertEquals(projection.days.size, projection.expected.size)
        assertEquals(ProjectedLow(-10_000, "2026-12-08"), projection.expectedLow)
        assertEquals(projection.expectedLow, projection.pessimisticLow)
        assertTrue(projection.expected.all { it == 10_000L })
    }
}
