package app.tandemforactual.data.queued

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals

/** Ten years of months read in one walk give each month what its own walk from the first month gives. */
class QueuedMonthsTest {
    @Test
    fun oneWalkOverEveryMonthReadsEachAsItsOwnWalkDoes() {
        val ids = generateSequence("2017-01") { ActualMonths.add(it, 1) }.take(YEARS * MONTHS_A_YEAR).toList()
        val months = ids.map { it to payload(month(it)) }
        val history =
            ids.map {
                BudgetRecordEntity(
                    "budget",
                    "budget-month",
                    it,
                    month(it),
                    "r",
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
            }
        val edits =
            listOf(
                edit(QueuedEditKind.SET_CATEGORY_AMOUNT, "gym", """{"month":"2019-03","amountMinor":5000}"""),
                edit(
                    QueuedEditKind.MOVE_BUDGET_MONEY,
                    "move",
                    """{"month":"2026-12","fromCategoryId":"rent","toCategoryId":"gym","amountMinor":1000}""",
                ),
                edit(QueuedEditKind.HOLD_BUDGET_NEXT_MONTH, "hold", """{"month":"2026-12","amountMinor":3000}"""),
                edit(QueuedEditKind.COPY_BUDGET_MONTH, "copy", """{"month":"2026-12","categoryIds":["gym"]}"""),
                edit(QueuedEditKind.DELETE_CATEGORY, "coffee", target = "rent"),
            )

        val walked = queuedMonths(months.reversed(), edits)

        assertEquals(ids, walked.map { it.first })
        walked.forEach { (id, month) -> assertEquals(payload(month(id)).withQueuedEdits(id, edits, history), month, id) }
    }

    private fun month(id: String) =
        """{"month":"$id","toBudget":1000,"incomeAvailable":50000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
            """"totalBudgeted":-45000,"totalSpent":-46000,"totalBalance":-1000,"totalIncome":50000,"categoryGroups":[""" +
            """{"id":"bills","is_income":false,"categories":[""" +
            """{"id":"rent","budgeted":40000,"spent":-40000,"balance":0,"carryover":false},""" +
            """{"id":"gym","budgeted":3000,"spent":-2000,"balance":1000,"carryover":false}]},""" +
            """{"id":"food","is_income":false,"categories":[""" +
            """{"id":"coffee","budgeted":2000,"spent":-4000,"balance":-2000,"carryover":false}]},""" +
            """{"id":"income","is_income":true,"categories":[{"id":"salary","is_income":true,"received":50000}]}]}"""

    private companion object {
        const val YEARS = 10
        const val MONTHS_A_YEAR = 12
    }
}
