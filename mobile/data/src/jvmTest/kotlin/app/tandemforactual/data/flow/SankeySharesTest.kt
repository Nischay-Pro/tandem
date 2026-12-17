package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals

/** Percentage labels checked against the ones Actual 26.11 and 26.12's own Sankey code gives the same graph. */
class SankeySharesTest {
    private fun shares(
        release: ActualRelease,
        transfers: Boolean = true,
        extra: String = "",
    ): Map<String, Double> {
        val month = """"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}"""
        val flow = sankeyCard(sankeyCardMeta(flowJson("""{"showTransfers":$transfers$extra,$month}""")), shareBudget, 20, release).flow!!
        return flow.nodes.associate { it.id to flow.share(it.id) }
    }

    private fun accounts(shares: Map<String, Double>) = shares.filterKeys { it.startsWith("account:") }

    @Test
    fun actual2611SharesEachColumnAndANodeWithNothingFlowingInIsWorthNothing() {
        val withTransfer = shares(ActualRelease.ACTUAL_26_11)
        val without = shares(ActualRelease.ACTUAL_26_11, transfers = false)

        assertShares(
            mapOf(
                "payee:p_work" to 1.0,
                "category:c_salary" to 1.0,
                "c_rent__negative" to 0.0,
                "account:a1" to 1.0,
                "account:a2" to 1.0,
                "group:g_every" to 1.0,
                "category:c_food" to 4000.0 / 6000,
                "category:c_rent" to 2000.0 / 6000,
            ),
            withTransfer,
        )
        assertShares(mapOf("account:a1" to 1.0, "account:a2" to 0.0), accounts(without))
    }

    @Test
    fun fromActual2612AccountsShareOneSumAndANodeWithNothingFlowingInCountsWhatFlowsOut() {
        val expected =
            mapOf(
                "payee:p_work" to 10000.0 / 10400,
                "payee:p_ret" to 400.0 / 10400,
                "category:c_salary" to 10000.0 / 10400,
                "c_rent__negative" to 400.0 / 10400,
                "account:a1" to 10400.0 / 13400,
                "account:a2" to 3000.0 / 13400,
                "group:g_every" to 1.0,
                "category:c_food" to 4000.0 / 6000,
                "category:c_rent" to 2000.0 / 6000,
            )

        assertShares(expected, shares(ActualRelease.ACTUAL_26_12))
        assertShares(accounts(expected), accounts(shares(ActualRelease.ACTUAL_26_12, transfers = false)))
    }

    @Test
    fun sharesAreWorkedOutBeforeTheCardDropsColumns() {
        val accountsOn = ""","layerFrom":"account","layerTo":"category""""

        assertShares(mapOf("account:a1" to 1.0, "account:a2" to 1.0), accounts(shares(ActualRelease.ACTUAL_26_11, extra = accountsOn)))
        assertShares(
            mapOf("account:a1" to 10400.0 / 13400, "account:a2" to 3000.0 / 13400),
            accounts(shares(ActualRelease.ACTUAL_26_12, extra = accountsOn)),
        )
    }

    private fun assertShares(
        expected: Map<String, Double>,
        actual: Map<String, Double>,
    ) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (id, share) -> assertEquals(share, actual.getValue(id), 1e-9, id) }
    }
}

/** March: salary into Checking, a transfer on to Savings, spending from both and a rent refund into Checking. */
private val shareBudget =
    FormulaBudget(
        listOf(
            """{"id":"s1","account":"a1","amount":10000,"date":"2026-03-01","payee":"p_work","category":"c_salary"}""",
            """{"id":"f1","account":"a1","amount":-3000,"date":"2026-03-03","payee":"p_shop","category":"c_food"}""",
            """{"id":"f2","account":"a2","amount":-1000,"date":"2026-03-04","payee":"p_shop","category":"c_food"}""",
            """{"id":"r1","account":"a2","amount":-2000,"date":"2026-03-05","payee":"p_land","category":"c_rent"}""",
            """{"id":"r2","account":"a1","amount":400,"date":"2026-03-06","payee":"p_ret","category":"c_rent"}""",
            """{"id":"t1","account":"a1","amount":-3000,"date":"2026-03-02","transfer_id":"t2"}""",
            """{"id":"t2","account":"a2","amount":3000,"date":"2026-03-02","transfer_id":"t1"}""",
        ).map(::flowJson),
        listOf(
            """{"id":"c_food","name":"Food","group_id":"g_every"}""",
            """{"id":"c_rent","name":"Rent","group_id":"g_every"}""",
            """{"id":"c_salary","name":"Salary","group_id":"g_inc","is_income":true}""",
        ).map(::flowJson),
        listOf("""{"id":"g_every","name":"Everyday"}""", """{"id":"g_inc","name":"Income","is_income":true}""").map(::flowJson),
        listOf(
            """{"id":"p_work","name":"Work"}""",
            """{"id":"p_shop","name":"Shop"}""",
            """{"id":"p_land","name":"Landlord"}""",
            """{"id":"p_ret","name":"Returns"}""",
        ).map(::flowJson),
        listOf("""{"id":"a1","name":"Checking","offbudget":false}""", """{"id":"a2","name":"Savings","offbudget":false}""").map(::flowJson),
        emptyList(),
        today = "2026-06-20",
    )
