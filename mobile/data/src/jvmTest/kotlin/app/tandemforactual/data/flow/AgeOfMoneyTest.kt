package app.tandemforactual.data.flow

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject

class AgeOfMoneyTest {
    private val accounts =
        listOf(
            """{"id":"a1","name":"Checking","offbudget":false}""",
            """{"id":"a3","name":"Savings"}""",
            """{"id":"a2","name":"Brokerage","offbudget":true}""",
        ).map(::flowJson)

    private val payees =
        listOf(
            """{"id":"p_shop","name":"Shop"}""",
            """{"id":"p_to_a1","name":"","transfer_acct":"a1"}""",
            """{"id":"p_to_a3","name":"","transfer_acct":"a3"}""",
            """{"id":"p_to_a2","name":"","transfer_acct":"a2"}""",
        ).map(::flowJson)

    private fun tx(
        id: String,
        amount: Long,
        date: String,
        account: String = "a1",
        extra: String = "",
    ): JsonObject = flowJson("""{"id":"$id","account":"$account","amount":$amount,"date":"$date"$extra}""")

    private fun age(
        transactions: List<JsonObject>,
        today: String = "2026-03-20",
        months: Int = 1,
    ) = AgeOfMoneyReader(accounts, payees, today).also { reader -> transactions.forEach(reader::add) }.finish(months)

    @Test
    fun outflowsSpendTheOldestMoneyFirst() {
        val transactions =
            listOf(
                tx("i1", 10_000, "2026-01-01"),
                tx("i2", 10_000, "2026-01-11"),
                tx("o1", -15_000, "2026-01-21"),
                tx("o2", -5_000, "2026-01-31"),
            )

        assertEquals(16, age(transactions, today = "2026-01-25").days)
        assertEquals(17, age(transactions).days)
    }

    @Test
    fun onlyTheLastTenOutflowsCount() {
        val transactions =
            listOf(tx("i1", 10_000, "2026-01-01"), tx("o0", -10_000, "2026-03-02"), tx("i2", 100_000, "2026-03-10")) +
                (1..10).map { tx("o$it", -10_000, "2026-03-20") }

        assertEquals(10, age(transactions).days)
    }

    @Test
    fun transfersBetweenOnBudgetAccountsAndOffBudgetAccountsAreLeftOut() {
        val transfers =
            listOf(
                tx("t1", -5_000, "2026-01-05", extra = ""","payee":"p_to_a3""""),
                tx("t2", 5_000, "2026-01-05", account = "a3", extra = ""","payee":"p_to_a1""""),
            )
        val transactions =
            transfers +
                listOf(
                    tx("i1", 4_000, "2026-01-01"),
                    tx("off1", 100_000, "2026-01-02", account = "a2"),
                    tx("off2", -50_000, "2026-01-03", account = "a2"),
                    tx("gone", -50_000, "2026-01-03", account = "a9"),
                    tx("out", -4_000, "2026-01-11", extra = ""","payee":"p_to_a2""""),
                    tx("in", 4_000, "2026-01-11", account = "a2", extra = ""","payee":"p_to_a1""""),
                )

        assertEquals(10, age(transactions).days)
        assertNull(age(transfers).days)
    }

    @Test
    fun splitsCountByTheirLines() {
        val transactions =
            listOf(
                tx("i1", 10_000, "2026-01-01"),
                tx("parent", -10_000, "2026-01-11", extra = ""","isParent":true"""),
                tx("line1", -6_000, "2026-01-11", extra = ""","isChild":true,"parentId":"parent""""),
                tx("line2", -4_000, "2026-01-11", extra = ""","is_child":true,"parent_id":"parent""""),
                tx("old", -1_000, "2026-01-11", extra = ""","is_parent":true"""),
            )

        assertEquals(10, age(transactions).days)
    }

    @Test
    fun refundsAreNewMoneyIn() {
        val transactions =
            listOf(
                tx("i1", 10_000, "2026-01-01"),
                tx("o1", -10_000, "2026-01-11"),
                tx("refund", 5_000, "2026-01-15", extra = ""","category":"c_food""""),
                tx("o2", -5_000, "2026-01-21"),
            )

        assertEquals(8, age(transactions).days)
    }

    @Test
    fun notEnoughHistoryHasNoValue() {
        assertEquals(AgeOfMoney(null, emptyList()), age(emptyList()))
        assertNull(age(listOf(tx("i1", 10_000, "2026-01-01"))).days)
        assertNull(age(listOf(tx("i1", 5_000, "2026-01-01"), tx("o1", -10_000, "2026-01-11"))).days)
        val opening =
            listOf(
                tx("start", 100_000, "2026-01-01", extra = ""","startingBalance":true"""),
                tx("start2", 100_000, "2026-01-01", account = "a3", extra = ""","starting_balance_flag":true"""),
                tx("o1", -10_000, "2026-01-11"),
            )
        assertNull(age(opening).days)
    }

    @Test
    fun theValueComesBackOnceTenOutflowsAreCovered() {
        val transactions =
            listOf(tx("o0", -10_000, "2026-01-01"), tx("i1", 100_000, "2026-01-02")) +
                (1..10).map { tx("o$it", -10_000, "2026-01-12") }

        assertNull(age(transactions, today = "2026-01-05").days)
        assertEquals(10, age(transactions).days)
    }

    @Test
    fun shuffledRecordsGiveTheSameResult() {
        val transactions =
            listOf(
                tx("i1", 10_000, "2026-01-01"),
                tx("i2", 7_000, "2026-01-11"),
                tx("o1", -3_000, "2026-01-11"),
                tx("o2", -3_000, "2026-01-11"),
                tx("o3", -8_000, "2026-02-01"),
                tx("i3", 9_000, "2026-02-05"),
                tx("o4", -6_000, "2026-02-20"),
                tx("o5", -6_000, "2026-03-01"),
            )
        val expected = age(transactions, months = 3)

        repeat(20) { seed -> assertEquals(expected, age(transactions.shuffled(Random(seed)), months = 3)) }
        assertEquals(0, age(listOf(tx("o1", -1_000, "2026-01-01"), tx("i1", 1_000, "2026-01-01"))).days)
    }

    @Test
    fun theTrendHasTheValueAtEachMonthEnd() {
        val transactions =
            listOf(
                tx("i1", 30_000, "2026-01-01"),
                tx("o1", -10_000, "2026-01-11"),
                tx("o2", -10_000, "2026-02-10"),
                tx("o3", -10_000, "2026-03-02"),
                tx("future", -10_000, "2026-04-01"),
                tx("bad", -10_000, "2026-3-1"),
                tx("zero", 0, "2026-03-03"),
                flowJson("""{"id":"undated","account":"a1","amount":-10000}"""),
                flowJson("""{"id":"no-amount","account":"a1","date":"2026-03-04"}"""),
            )

        val result = age(transactions, months = 4)

        assertEquals(36, result.days)
        assertEquals(
            listOf(AgeOfMoneyPoint("2026-01", 10), AgeOfMoneyPoint("2026-02", 25), AgeOfMoneyPoint("2026-03", 36)),
            result.trend,
        )
        val acrossNewYear = age(listOf(tx("o1", -1, "2025-12-01"), tx("i1", 1, "2025-12-01")), today = "2026-01-05", months = 2)
        assertEquals(listOf("2025-12", "2026-01"), acrossNewYear.trend.map { it.month })
    }
}
