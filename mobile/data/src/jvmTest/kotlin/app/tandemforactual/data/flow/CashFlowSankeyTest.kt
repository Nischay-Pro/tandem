package app.tandemforactual.data.flow

import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CashFlowSankeyTest {
    @Test
    fun incomeFromEachPayeeFlowsThroughIncomeIntoGroupsAndCategoriesWithTheRestSaved() {
        val flow = sankey("2026-03-01", "2026-03-31", CashFlowSource.PAYEES, maxNodes = 10)

        assertEquals(
            setOf(
                "payee:p_work>income=300000",
                "payee:p_side>income=50000",
                "no-payee>income=7000",
                "income>group:g_home=100000",
                "income>group:g_every=18000",
                "group:g_home>category:c_rent=100000",
                "group:g_every>category:c_food=15000",
                "group:g_every>category:c_fun=3000",
                "income>saved=239000",
            ),
            flow.linkText(),
        )
        assertEquals(listOf("payee:p_work", "payee:p_side", "no-payee"), flow.column(FlowLayer.PAYEE))
        assertEquals(listOf("group:g_home", "group:g_every", "saved"), flow.column(FlowLayer.CATEGORY_GROUP))
        assertEquals(listOf("category:c_rent", "category:c_food", "category:c_fun"), flow.column(FlowLayer.CATEGORY))
        assertEquals(357000L, flow.value("income"))
        assertEquals(357000L, flow.total)
        val into = flow.links.filter { it.to == "income" }.sumOf { it.amount }
        val out = flow.links.filter { it.from == "income" }.sumOf { it.amount }
        assertEquals(into, out)
        assertEquals("Work", flow.node("payee:p_work")?.name)
        assertEquals(FlowNodeKind.NO_PAYEE, flow.node("no-payee")?.kind)
    }

    @Test
    fun spendingBeyondIncomeComesInAsOverspent() {
        val flow = sankey("2026-03-02", "2026-03-04", CashFlowSource.INCOME_CATEGORIES, maxNodes = 10)

        assertEquals(listOf("overspent"), flow.column(FlowLayer.INCOME_CATEGORY))
        assertEquals(115000L, flow.links.single { it.from == "overspent" }.amount)
        assertNull(flow.node("saved"))
        assertEquals(FlowTone.NEGATIVE, flow.tone(flow.node("overspent")!!))
    }

    @Test
    fun incomeCategoriesAndUncategorizedDepositsCanBeTheSources() {
        val flow = sankey("2026-03-01", "2026-03-31", CashFlowSource.INCOME_CATEGORIES, maxNodes = 10)

        assertEquals(listOf("category:c_salary", "category:c_bonus", "uncategorized"), flow.column(FlowLayer.INCOME_CATEGORY))
        assertEquals(FlowNodeKind.UNCATEGORIZED, flow.node("uncategorized")?.kind)
        assertEquals(7000L, flow.value("uncategorized"))
    }

    @Test
    fun smallNodesAreFoldedIntoOtherPerColumnAndPerGroup() {
        val flow = sankey("2026-03-01", "2026-03-31", CashFlowSource.PAYEES, maxNodes = 2)

        assertEquals(listOf("payee:p_work", "payee__other"), flow.column(FlowLayer.PAYEE))
        val payees = flow.node("payee__other")!!
        assertEquals(
            listOf(FlowPart(FlowNodeKind.NO_PAYEE, "", 7000, null), FlowPart(FlowNodeKind.PAYEE, "Side gig", 50000, "p_side")),
            payees.parts,
        )
        assertNull(flow.filters(payees))
        assertEquals(57000L, flow.value("payee__other"))
        assertEquals(listOf("category:c_rent", "group:g_every__other"), flow.column(FlowLayer.CATEGORY))
        assertEquals(listOf("Fun", "Food"), flow.node("group:g_every__other")!!.parts.map { it.name })
        assertEquals(
            listOf(FlowFilter(FlowFilterField.CATEGORY, listOf("c_fun", "c_food"), "Fun, Food")),
            flow.filters(flow.node("group:g_every__other")!!),
        )
        assertEquals(
            listOf(FlowFilter(FlowFilterField.CATEGORY_GROUP, listOf("g_every"), "Everyday")),
            flow.filters(flow.node("group:g_every")!!),
        )
        assertEquals(listOf(FlowFilter(FlowFilterField.INCOME, emptyList(), "")), flow.filters(flow.node("income")!!))
        assertTrue("group:g_every>group:g_every__other=18000" in flow.linkText())
        assertEquals(FlowTone.OTHER, flow.tone(payees))
    }

    @Test
    fun aPeriodWithNothingInItHasNoFlow() {
        val flow = sankey("2025-01-01", "2025-01-31", CashFlowSource.PAYEES, maxNodes = 10)

        assertTrue(flow.nodes.isEmpty())
        assertTrue(flow.links.isEmpty())
        assertEquals(0L, flow.total)
    }

    @Test
    fun incomeAndSpendingMatchTheCountingModule() {
        val budget = flowBudget(MARCH + INCOME_GROUP_EXTRA, extraCategories = INCOME_RULE_CATEGORIES)
        val book = budget.forCounting(emptyMap())
        val counted = Counting.flows(book, WHOLE_MARCH, CountingCurrency("USD", emptyList()), CountingOptions())
        val flow = sankey("2026-03-01", "2026-03-31", CashFlowSource.INCOME_CATEGORIES, maxNodes = 50, budget)

        assertEquals(counted.incomeMinor, flow.links.filter { it.to == "income" }.sumOf { it.amount })
        assertEquals(
            counted.spendingMinor,
            flow.links.filter { it.from == "income" && flow.node(it.to)?.kind != FlowNodeKind.SAVED }.sumOf { it.amount },
        )
        assertEquals(4_000L, flow.value("category:c_group_income"))
        assertEquals(1_500L, flow.value("category:c_numeric"))
        assertNull(flow.node("category:c_start"))
        assertNull(flow.node("category:c_gone"))
    }

    @Test
    fun incomeWithoutAKnownTransactionComesFromNoPayee() {
        val book = flowBudget(MARCH).forCounting(emptyMap())
        val rows = Counting.rows(book, WHOLE_MARCH, CountingCurrency("USD", emptyList()), CountingOptions()).rows
        val orphan = rows.first { it.kind == FlowKind.INCOME }.let { it.copy(transaction = it.transaction.copy(payeeId = "unknown")) }
        val flow = cashFlowSankey(sourcesOf(flowBudget(emptyList())), listOf(orphan), CashFlowSource.PAYEES, maxNodes = 10)

        assertEquals(listOf("no-payee"), flow.column(FlowLayer.PAYEE))
    }

    private fun sankey(
        from: String,
        through: String,
        source: CashFlowSource,
        maxNodes: Int,
        budget: FormulaBudget = flowBudget(MARCH),
    ): MoneyFlow {
        val rows = Counting.rows(budget.forCounting(emptyMap()), CountingWindow(from, through, soFar = false), USD, CountingOptions())
        return cashFlowSankey(sourcesOf(budget), rows.rows, source, maxNodes)
    }

    private fun sourcesOf(budget: FormulaBudget) = CountingSources(emptyList(), budget.categories, GROUPS, budget.payees, budget.accounts)

    private companion object {
        val WHOLE_MARCH = CountingWindow("2026-03-01", "2026-03-31", soFar = false)
        val USD = CountingCurrency("USD", emptyList())
    }
}
