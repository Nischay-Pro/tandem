package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Sankey cards checked against the graphs Actual 26.11 and 26.12's own Sankey code builds from the same budgets. */
class SankeyCardReleasesTest {
    private val spentBudget = flowBudget(MARCH + SPENT_EXTRA, BUDGET_MONTHS)

    private fun card(
        meta: String,
        release: ActualRelease,
        budget: FormulaBudget = spentBudget,
    ) = sankeyCard(sankeyCardMeta(flowJson(meta)), budget, 20, release)

    @Test
    fun actual2611AddsUpEachCategoryPerAccountAcrossPayees() {
        val flow = card(MARCH_FRAME, ActualRelease.ACTUAL_26_11).flow!!

        assertEquals(
            setOf(
                "payee:p_work>category:c_salary=300000",
                "category:c_salary>account:a1=300000",
                "payee:p_side>category:c_bonus=50000",
                "category:c_bonus>account:a1=54000",
                "account:a1>c_salary__negative=1000",
                "account:a1>group:g_home=97500",
                "group:g_home>category:c_rent=97500",
                "account:a1>group:g_every=18000",
                "account:a2>group:g_every=99999",
                "group:g_every>category:c_food=114999",
                "group:g_every>category:c_fun=3000",
            ),
            flow.linkText(),
        )
    }

    @Test
    fun actual2611KeepsEachAccountsOwnTotalsWhenAccountsAreGrouped() {
        val flow =
            card(
                """{"groupAccounts":true,"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}""",
                ActualRelease.ACTUAL_26_11,
            ).flow!!

        assertEquals(
            setOf(
                "payee:p_work>category:c_salary=300000",
                "category:c_salary>all_accounts=300000",
                "payee:p_side>category:c_bonus=50000",
                "category:c_bonus>all_accounts=54000",
                "all_accounts>c_salary__negative=1000",
                "all_accounts>group:g_home=97500",
                "group:g_home>category:c_rent=97500",
                "all_accounts>group:g_every=117999",
                "group:g_every>category:c_food=114999",
                "group:g_every>category:c_fun=3000",
            ),
            flow.linkText(),
        )
    }

    @Test
    fun refundsFromAnotherPayeeShowOnTheirOwnFromActual2612AndTransfersBetweenAccountsShowInBoth() {
        val latest = card(TRANSFERS_MARCH, ActualRelease.ACTUAL_26_12, transferBudget)
        val older = card(TRANSFERS_MARCH, ActualRelease.ACTUAL_26_11, transferBudget)

        assertEquals(
            setOf(
                "account:a1>account:a2=7000",
                "payee:p_work>category:c_salary=50000",
                "category:c_salary>account:a1=50700",
                "payee:p_other>c_food__negative=1000",
                "c_food__negative>account:a1=1000",
                "account:a1>group:g_every=13000",
                "group:g_every>category:c_food=6000",
                "group:g_every>category:c_fun=7000",
            ),
            latest.flow!!.linkText(),
        )
        assertEquals(
            setOf(
                "account:a1>account:a2=7000",
                "payee:p_work>category:c_salary=50000",
                "category:c_salary>account:a1=50700",
                "account:a1>group:g_every=12000",
                "group:g_every>category:c_food=5000",
                "group:g_every>category:c_fun=7000",
            ),
            older.flow!!.linkText(),
        )
        assertFalse(latest.transfersLeftOut)
        assertFalse(older.transfersLeftOut)
    }

    @Test
    fun transfersThatGoRoundInACircleCancelOutFromActual2612() {
        val april = """{"showTransfers":true,"timeFrame":{"start":"2026-04","end":"2026-04","mode":"static"}}"""

        assertTrue(card(april, ActualRelease.ACTUAL_26_11, transferBudget).transfersLeftOut)
        val latest = card(april, ActualRelease.ACTUAL_26_12, transferBudget)
        assertFalse(latest.transfersLeftOut)
        assertEquals(setOf("account:a1>group:g_every=800", "group:g_every>category:c_food=800"), latest.flow!!.linkText())
    }

    @Test
    fun noTransfersAreLeftOutWhereActualDrawsThemOrShowsNone() {
        val release = ActualRelease.ACTUAL_26_12
        val grouped = """{"groupAccounts":true,"showTransfers":true,"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""
        val oneSide =
            """{"showTransfers":true,"conditions":[{"field":"account","op":"is","value":"a1"}],
            "timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""
        val noAccounts =
            """{"showTransfers":true,"layerFrom":"category_group","layerTo":"category",
            "timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""
        val budgeted = """{"mode":"budgeted","showTransfers":true,"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""

        assertFalse(card(MARCH_FRAME, release, transferBudget).transfersLeftOut)
        assertFalse(card(grouped, release, transferBudget).transfersLeftOut)
        assertFalse(card(oneSide, release, transferBudget).transfersLeftOut)
        assertFalse(card(noAccounts, release, transferBudget).transfersLeftOut)
        assertFalse(card(budgeted, release, transferBudget).transfersLeftOut)
        assertFalse(
            card("""{"showTransfers":true,"conditions":[{"field":"payee_name","op":"is","value":"x"}]}""", release).transfersLeftOut,
        )
    }

    @Test
    fun periodsCoverWholeMonthsWithinTheMonthsThatHaveTransactions() {
        val release = ActualRelease.ACTUAL_26_12
        val days = card("""{"timeFrame":{"start":"2026-01-10","end":"2026-01-25","mode":"sliding-window"}}""", release)
        val all = card("""{"timeFrame":{"start":"2025-06","end":"2025-07","mode":"full"}}""", release)
        val lastYear = card("""{"timeFrame":{"mode":"lastYear"}}""", release)
        val default = card("{}", release)

        assertEquals(listOf("2026-03", "2026-03", "2026-03-01", "2026-03-31"), days.months())
        assertEquals(listOf("2025-06", "2026-03", "2026-02-01", "2026-03-31"), all.months())
        assertEquals(listOf("2025-01", "2025-12", "2026-02-01", "2026-02-28"), lastYear.months())
        assertEquals(setOf("account:a1>group:g_every=1000", "group:g_every>category:c_food=1000"), lastYear.flow!!.linkText())
        assertEquals(listOf("2025-10", "2026-03", "2026-02-01", "2026-03-31"), default.months())
        assertEquals(115999L, default.flow!!.value("category:c_food"))
    }

    @Test
    fun allTimeReachesTheLatestTransactionsMonthAndABudgetWithoutTransactionsUsesToday() {
        val release = ActualRelease.ACTUAL_26_12
        val later = flowBudget(listOf("""{"id":"l1","account":"a1","amount":-100,"date":"2026-06-02","category":"c_fun"}"""))

        assertEquals(
            listOf("2026-01", "2026-06", "2026-06-01", "2026-06-30"),
            card("""{"timeFrame":{"start":"2026-01","end":"2026-01","mode":"full"}}""", release, later).months(),
        )
        val empty = card(MARCH_FRAME, release, flowBudget(emptyList()))
        assertEquals(listOf("2026-03", "2026-03", "2026-03-01", "2026-03-31"), empty.months())
        assertTrue(empty.flow!!.links.isEmpty())
    }

    private fun SankeyCard.months() = listOf(startMonth, endMonth, fromDate, throughDate)
}

private const val MARCH_FRAME = """{"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""
private const val TRANSFERS_MARCH = """{"showTransfers":true,"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""

/** Spending refunded by another payee, a deleted payee's income, transfers between on-budget accounts, and a loop of transfers. */
private val transferBudget =
    FormulaBudget(
        listOf(
            """{"id":"f1","account":"a1","amount":-6000,"date":"2026-03-02","payee":"p_shop","category":"c_food"}""",
            """{"id":"f2","account":"a1","amount":1000,"date":"2026-03-03","payee":"p_other","category":"c_food"}""",
            """{"id":"f3","account":"a2","amount":-2000,"date":"2026-03-04","payee":"p_shop","category":"c_food"}""",
            """{"id":"f4","account":"a2","amount":2000,"date":"2026-03-05","payee":"p_shop","category":"c_food"}""",
            """{"id":"i1","account":"a1","amount":50000,"date":"2026-03-01","payee":"p_work","category":"c_salary"}""",
            """{"id":"i2","account":"a1","amount":700,"date":"2026-03-06","payee":"p_gone","category":"c_salary"}""",
            """{"id":"x1","account":"a1","amount":-10000,"date":"2026-03-10","transfer_id":"x2"}""",
            """{"id":"x2","account":"a2","amount":10000,"date":"2026-03-10","transfer_id":"x1"}""",
            """{"id":"y1","account":"a2","amount":-3000,"date":"2026-03-11","transfer_id":"y2"}""",
            """{"id":"y2","account":"a1","amount":3000,"date":"2026-03-11","transfer_id":"y1"}""",
            """{"id":"o1","account":"a1","amount":-7000,"date":"2026-03-12","transfer_id":"o2","category":"c_fun"}""",
            """{"id":"o2","account":"a4","amount":7000,"date":"2026-03-12","transfer_id":"o1"}""",
            """{"id":"z1","account":"a1","amount":-500,"date":"2026-04-01","transfer_id":"z2"}""",
            """{"id":"z2","account":"a2","amount":500,"date":"2026-04-01","transfer_id":"z1"}""",
            """{"id":"w1","account":"a2","amount":-500,"date":"2026-04-02","transfer_id":"w2"}""",
            """{"id":"w2","account":"a3","amount":500,"date":"2026-04-02","transfer_id":"w1"}""",
            """{"id":"v1","account":"a3","amount":-500,"date":"2026-04-03","transfer_id":"v2"}""",
            """{"id":"v2","account":"a1","amount":500,"date":"2026-04-03","transfer_id":"v1"}""",
            """{"id":"r1","account":"a1","amount":-800,"date":"2026-04-04","payee":"p_shop","category":"c_food"}""",
        ).map(::flowJson),
        listOf(
            """{"id":"c_food","name":"Food","group_id":"g_every"}""",
            """{"id":"c_fun","name":"Fun","group_id":"g_every"}""",
            """{"id":"c_salary","name":"Salary","group_id":"g_inc","is_income":true}""",
        ).map(::flowJson),
        listOf("""{"id":"g_every","name":"Everyday"}""", """{"id":"g_inc","name":"Income","is_income":true}""").map(::flowJson),
        listOf(
            """{"id":"p_shop","name":"Shop"}""",
            """{"id":"p_other","name":"Other shop"}""",
            """{"id":"p_work","name":"Work"}""",
        ).map(::flowJson),
        listOf(
            """{"id":"a1","name":"Checking","offbudget":false}""",
            """{"id":"a2","name":"Savings","offbudget":false}""",
            """{"id":"a3","name":"Card","offbudget":false}""",
            """{"id":"a4","name":"Brokerage","offbudget":true}""",
        ).map(::flowJson),
        emptyList(),
        today = "2026-04-20",
    )
