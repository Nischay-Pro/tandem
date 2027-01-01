package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Cases from Actual's `schedule-template.db.test.ts`: a payment linked long before a schedule's first date. */
class GoalScheduleEarlyPaymentTest {
    private val parity = GoalTemplateParityTest()

    private fun budgeted(
        release: ActualRelease,
        date: String,
        amount: Long,
        paid: String,
        month: String,
        today: String,
        balance: Long = 0,
    ): Long {
        val db = parity.fixture("editor").db
        val account = db.first("SELECT id FROM accounts WHERE offbudget = 0 AND tombstone = 0")!!["id"]
        val group = db.first("SELECT id FROM category_groups WHERE is_income = 0 AND tombstone = 0")!!["id"]
        db.execute("INSERT INTO categories (id, name, cat_group, is_income, tombstone) VALUES ('bills', 'Bills', ?, 0, 0)", group)
        db.execute("INSERT INTO category_mapping (id, transferId) VALUES ('bills', 'bills')")
        db.execute(
            "INSERT INTO rules (id, stage, conditions_op, conditions, actions, tombstone) VALUES ('rent-rule', NULL, 'and', ?, ?, 0)",
            """[{"op":"is","field":"date","value":$date},{"op":"is","field":"amount","value":$amount}]""",
            """[{"op":"link-schedule","value":"rent"}]""",
        )
        db.execute("INSERT INTO schedules (id, rule, name, completed, tombstone) VALUES ('rent', 'rent-rule', 'Rent', 0, 0)")
        db.execute(
            "INSERT INTO transactions (id, acct, category, amount, date, schedule, isParent, isChild, tombstone) " +
                "VALUES ('paid', ?, 'bills', ?, ?, 'rent', 0, 0, 0)",
            account,
            amount,
            ActualMonths.dateInt(paid),
        )
        val template = GoalTemplate.fromJson(Json.parseToJsonElement(TEMPLATE).jsonObject)
        val budget = GoalTemplateBudget(db, month, today, release, false, emptyMap())
        val category = GoalCategory("bills", "Bills", false)
        val legacy = release.legacy ?: return GoalScheduleForecast(budget, category).run(listOf(template), balance)
        return legacy.schedules(budget, category, listOf(template), balance, balance)
    }

    @Test
    fun aPaymentOfAYearBeforeTheFirstDateLeavesTheBillDueFrom27_1() {
        val yearly = """{"start":"2027-03-15","frequency":"yearly","interval":1}"""
        listOf("2026-12-05", "2027-03-05").forEach { today ->
            fun on(release: ActualRelease) = budgeted(release, yearly, -12_000, "2026-03-15", "2027-03", today, balance = 9_000)
            assertEquals(3_000L, on(ActualRelease.ACTUAL_27_1), today)
            assertEquals(0L, on(ActualRelease.ACTUAL_26_12), today)
            // 26.11 never looked at linked payments.
            assertEquals(3_000L, on(ActualRelease.ACTUAL_26_11), today)
        }
    }

    @Test
    fun aPaymentUpToHalfAnIntervalBeforeTheFirstDateSettlesIt() {
        val monthly = """{"start":"2024-11-01","frequency":"monthly","interval":1}"""

        fun on(
            release: ActualRelease,
            paid: String,
        ) = budgeted(release, monthly, -10_000, paid, "2024-11", "2024-10-26")
        listOf("2024-10-25", "2024-10-17").forEach { assertEquals(5_000L, on(ActualRelease.ACTUAL_27_1, it), it) }
        assertEquals(10_000L, on(ActualRelease.ACTUAL_27_1, "2024-10-16"))
        assertEquals(5_000L, on(ActualRelease.ACTUAL_26_12, "2024-10-16"))
        assertEquals(10_000L, on(ActualRelease.ACTUAL_26_11, "2024-10-16"))
    }

    @Test
    fun aDateThatHappensOnceIsSettledByItsPaymentHoweverEarly() {
        assertEquals(0L, budgeted(ActualRelease.ACTUAL_27_1, "\"2024-11-01\"", -10_000, "2024-01-15", "2024-11", "2024-10-26"))
    }
}

private const val TEMPLATE = """{"type":"schedule","scheduleId":"rent","priority":0,"directive":"template"}"""
