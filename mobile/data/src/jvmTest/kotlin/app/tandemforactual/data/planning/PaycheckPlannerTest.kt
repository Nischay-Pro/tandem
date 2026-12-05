package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class PaycheckPlannerTest {
    private fun monthly(start: String) =
        """{"start":"$start","frequency":"monthly","interval":1,"patterns":[],""" +
            """"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""

    private val everyOtherFriday =
        """{"start":"2026-11-27","frequency":"weekly","interval":2,"patterns":[],""" +
            """"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""

    private val rent = PlannedSchedule("rent", "Rent", "housing", -120_000, "2027-01-01", monthly("2026-11-01"))
    private val phone = PlannedSchedule("phone", "Phone", "phone", -6_000, "2026-12-09", monthly("2026-11-09"))
    private val gym = PlannedSchedule("gym", "Gym", null, -3_000, "2026-12-15", monthly("2026-11-15"))
    private val stream = PlannedSchedule("stream", "Streaming", "fun", -1_500, "2026-12-20", "\"2026-12-20\"")
    private val salary = PlannedSchedule("salary", "Salary", "income", 250_000, "2026-12-11", everyOtherFriday)

    @Test
    fun keepsThePayScheduleAsJson() {
        val pay = PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11", 250_000, "salary")
        assertEquals(pay, PaySchedule.fromJson(pay.toJson()))
        assertEquals(PaySchedule(PayFrequency.IRREGULAR), PaySchedule.fromJson(PaySchedule(PayFrequency.IRREGULAR).toJson()))
        assertNull(PaySchedule.fromJson(JsonObject(mapOf("frequency" to JsonPrimitive("FORTNIGHTLY")))))
        assertEquals(
            PaySchedule(PayFrequency.MONTHLY),
            PaySchedule.fromJson(JsonObject(mapOf("frequency" to JsonPrimitive("MONTHLY"), "nextPayday" to JsonPrimitive("soon")))),
        )
    }

    @Test
    fun paydaysFollowTheFrequency() {
        val weekly = PaySchedule(PayFrequency.WEEKLY, "2026-12-01")
        assertEquals(listOf("2026-12-08", "2026-12-15"), weekly.paydays("2026-12-05", "2026-12-20"))
        assertEquals(listOf("2026-12-08", "2026-12-15"), weekly.copy(nextPayday = "2026-12-22").paydays("2026-12-05", "2026-12-20"))
        assertEquals(
            listOf("2026-12-05", "2026-12-19"),
            PaySchedule(PayFrequency.BIWEEKLY, "2026-12-05").paydays("2026-12-05", "2026-12-20"),
        )
        assertEquals(emptyList(), PaySchedule(PayFrequency.WEEKLY).paydays("2026-12-05", "2026-12-20"))
        assertEquals(
            listOf("2027-01-31", "2027-02-15", "2027-02-28"),
            PaySchedule(PayFrequency.SEMIMONTHLY).paydays("2027-01-20", "2027-03-01"),
        )
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31"),
            PaySchedule(PayFrequency.MONTHLY, "2026-10-31").paydays("2027-01-01", "2027-03-31"),
        )
        assertEquals(emptyList(), PaySchedule(PayFrequency.MONTHLY).paydays("2027-01-01", "2027-03-31"))
        assertEquals(emptyList(), PaySchedule(PayFrequency.IRREGULAR).paydays("2027-01-01", "2027-03-31"))
        assertEquals(emptyList(), PaySchedule(PayFrequency.SCHEDULE, scheduleId = "salary").paydays("2027-01-01", "2027-03-31"))
    }

    @Test
    fun weeklyPayFallsOnTheChosenWeekday() {
        val fridays = PaySchedule(PayFrequency.WEEKLY, weekday = 5)
        assertEquals(fridays, PaySchedule.fromJson(fridays.toJson()))
        assertEquals(listOf("2026-12-11", "2026-12-18"), fridays.paydays("2026-12-06", "2026-12-20"))
        assertEquals(listOf("2026-12-04", "2026-12-11"), fridays.paydays("2026-12-04", "2026-12-11"))
        assertEquals(listOf("2026-12-07"), fridays.copy(weekday = 1, nextPayday = "2026-12-11").paydays("2026-12-05", "2026-12-10"))
        assertEquals(null, PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11", weekday = 5).toJson()["weekday"])

        fun stored(day: Int) =
            PaySchedule.fromJson(JsonObject(mapOf("frequency" to JsonPrimitive("WEEKLY"), "weekday" to JsonPrimitive(day))))
        assertEquals(7, stored(7)?.weekday)
        assertEquals(5, fridays.paydayWeekday)
        assertEquals(5, PaySchedule(PayFrequency.WEEKLY, "2026-12-11").paydayWeekday)
        assertNull(PaySchedule(PayFrequency.WEEKLY).paydayWeekday)
        assertNull(stored(8)?.weekday)
        assertNull(stored(0)?.weekday)
    }

    @Test
    fun twiceAMonthUsesTheChosenDaysAndAShortMonthsLastDay() {
        val firstAndFifteenth = PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(1, 15))
        assertEquals(firstAndFifteenth, PaySchedule.fromJson(firstAndFifteenth.toJson()))
        assertEquals(listOf("2027-01-15", "2027-02-01", "2027-02-15"), firstAndFifteenth.paydays("2027-01-10", "2027-02-20"))
        val late = PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(31, 30))
        assertEquals(listOf("2027-01-30", "2027-01-31", "2027-02-28", "2027-03-30"), late.paydays("2027-01-01", "2027-03-30"))
        assertEquals(
            listOf("2028-02-05", "2028-02-20"),
            PaySchedule(PayFrequency.SEMIMONTHLY, payDays = listOf(20, 5)).paydays("2028-02-01", "2028-02-29"),
        )

        fun stored(vararg days: JsonElement) =
            PaySchedule.fromJson(JsonObject(mapOf("frequency" to JsonPrimitive("SEMIMONTHLY"), "payDays" to JsonArray(days.toList()))))
        assertEquals(listOf(5, 20), stored(JsonPrimitive(20), JsonPrimitive(5))?.payDays)
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, stored(JsonPrimitive(5))?.payDays)
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, stored(JsonPrimitive(5), JsonPrimitive(5))?.payDays)
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, stored(JsonPrimitive(0), JsonPrimitive(32))?.payDays)
        assertEquals(PaySchedule.DEFAULT_PAY_DAYS, stored(JsonPrimitive("x"), JsonPrimitive(5))?.payDays)
        assertEquals(
            PaySchedule.DEFAULT_PAY_DAYS,
            PaySchedule.fromJson(JsonObject(mapOf("frequency" to JsonPrimitive("SEMIMONTHLY"))))?.payDays,
        )
        assertEquals(null, PaySchedule(PayFrequency.MONTHLY, payDays = listOf(1, 15)).toJson()["payDays"])
        assertTrue(PaySchedule.valid(listOf(1, 31)))
        assertFalse(PaySchedule.valid(listOf(31, 31)))
    }

    @Test
    fun aFollowedScheduleGivesThePaydaysAfterToday() {
        val pay = PaySchedule(PayFrequency.SCHEDULE, scheduleId = "salary")
        assertEquals(listOf("2026-12-11", "2026-12-25"), PaycheckPlanner.paydays(pay, "2026-12-05", salary).take(2))
        assertEquals(
            listOf("2026-12-11", "2026-12-25"),
            PaycheckPlanner.paydays(pay, "2026-12-05", salary.copy(nextDate = "2026-11-27")).take(2),
        )
        assertEquals(emptyList(), PaycheckPlanner.paydays(pay, "2026-12-05", null))
        assertEquals("2026-12-11", PaycheckPlanner.paydays(PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11"), "2026-12-05", null).first())
    }

    @Test
    fun eachPaycheckCoversTheBillsDueBeforeTheNext() {
        val pay = PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11")
        val plan =
            PaycheckPlanner.plan(pay, "2026-12-05", listOf(rent, phone, gym, stream, salary), mapOf("phone" to 4_000L, "housing" to -500L))

        assertEquals(
            PayPeriod("2026-12-05", "2026-12-11", listOf(PaycheckShare("phone", 2_000, listOf(bill(phone, "2026-12-09"))))),
            plan.current,
        )
        assertEquals(listOf("2026-12-11", "2026-12-25", "2027-01-08"), plan.upcoming.map { it.start })
        assertEquals(PaycheckShare("fun", 1_500, listOf(bill(stream, "2026-12-20"))), plan.upcoming[0].shares.single())
        assertEquals(120_000, plan.upcoming[1].totalMinor)
        assertEquals(
            listOf(bill(phone, "2027-01-09")),
            plan.upcoming[2]
                .shares
                .single()
                .bills,
        )
        assertEquals("2027-01-22", plan.upcoming[2].end)
        assertEquals(1, plan.uncategorizedBills)

        val funded = PaycheckPlanner.plan(pay, "2026-12-05", listOf(phone, stream), mapOf("phone" to 20_000L, "fun" to 5_000L))
        assertEquals(0, funded.current.totalMinor)
        assertEquals(emptyList(), funded.upcoming.flatMap { it.shares })
        assertEquals(0, funded.uncategorizedBills)
    }

    @Test
    fun withoutPaydaysTheNextThirtyDaysAreOneStretch() {
        val plan =
            PaycheckPlanner.plan(
                PaySchedule(PayFrequency.SCHEDULE, scheduleId = "gone"),
                "2026-12-05",
                listOf(phone, stream),
                emptyMap(),
            )
        assertEquals("2027-01-04", plan.current.end)
        assertEquals(listOf("phone", "fun"), plan.current.shares.map { it.categoryId })
        assertEquals(emptyList(), plan.upcoming)
    }

    @Test
    fun assigningNowFundsTheEarliestBillsFirst() {
        val period =
            PayPeriod(
                "2026-12-05",
                "2026-12-11",
                listOf(
                    PaycheckShare("phone", 2_000, emptyList()),
                    PaycheckShare("fun", 1_500, emptyList()),
                    PaycheckShare("car", 900, emptyList()),
                ),
            )
        assertEquals(listOf("phone" to 2_000L, "fun" to 500L), PaycheckPlanner.assignNow(period, 2_500))
        assertEquals(emptyList(), PaycheckPlanner.assignNow(period, -100))
    }

    @Test
    fun findsTheMonthsWithAnExtraPaycheck() {
        assertEquals(
            listOf("2027-04", "2027-10"),
            PaycheckPlanner.extraPaycheckMonths(PaySchedule(PayFrequency.BIWEEKLY, "2026-12-11"), "2026-12-05"),
        )
        assertEquals(
            listOf("2027-01", "2027-04", "2027-07", "2027-10"),
            PaycheckPlanner.extraPaycheckMonths(PaySchedule(PayFrequency.WEEKLY, "2026-12-11"), "2026-12-05"),
        )
        assertEquals(emptyList(), PaycheckPlanner.extraPaycheckMonths(PaySchedule(PayFrequency.MONTHLY, "2026-12-11"), "2026-12-05"))
    }

    private fun bill(
        schedule: PlannedSchedule,
        date: String,
    ) = DueBill(schedule.id, schedule.name, schedule.categoryId!!, date, -schedule.amountMinor)
}
