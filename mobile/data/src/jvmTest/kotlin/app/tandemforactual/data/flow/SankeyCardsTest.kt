package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject

class SankeyCardsTest {
    private val spentBudget = flowBudget(MARCH + SPENT_EXTRA, BUDGET_MONTHS)

    private fun meta(text: String) = sankeyCardMeta(flowJson(text))

    @Test
    fun missingMetaUsesActualsDefaults() {
        val meta = sankeyCardMeta(null)

        assertEquals(SankeyMode.SPENT, meta.mode)
        assertEquals(15, meta.topN)
        assertEquals(FlowSort.PER_GROUP, meta.sort)
        assertFalse(meta.showPercentages)
        assertFalse(meta.groupAccounts)
        assertEquals(FlowLayer.PAYEE to FlowLayer.CATEGORY, meta.layerFrom to meta.layerTo)
        assertEquals(JsonObject(emptyMap()), meta.timeFrame)
        assertTrue(meta.conditions.isEmpty())
        assertNull(meta.conditionsOp)
    }

    @Test
    fun savedSettingsAreReadAndNamedFiltersLeftOut() {
        val meta =
            meta(
                """{"mode":"budgeted","topNcategories":5,"categorySort":"budget-order","showPercentages":true,"groupAccounts":true,
                "layerFrom":"account","layerTo":"category_group",
                "timeFrame":{"start":"2026-01","end":"2026-03-15","mode":"static","extra":1},
                "conditions":[{"field":"category","op":"is","value":"c"},{"field":"payee","op":"is","customName":"named"},"bad"],
                "conditionsOp":"or"}""",
            )

        assertEquals(SankeyMode.BUDGETED, meta.mode)
        assertEquals(5, meta.topN)
        assertEquals(FlowSort.BUDGET_ORDER, meta.sort)
        assertTrue(meta.showPercentages)
        assertTrue(meta.groupAccounts)
        assertEquals(FlowLayer.ACCOUNT to FlowLayer.CATEGORY_GROUP, meta.layerFrom to meta.layerTo)
        assertEquals(flowJson("""{"start":"2026-01","end":"2026-03-15","mode":"static"}"""), meta.timeFrame)
        assertEquals(2, meta.conditions.size)
        assertEquals("or", meta.conditionsOp)
    }

    @Test
    fun badSettingsFallBackSafely() {
        val bad =
            meta(
                """{"mode":5,"topNcategories":"7","categorySort":"global","layerFrom":"category","layerTo":"payee",
                "timeFrame":{"start":"garbage","end":12,"mode":"static"},"conditions":"nope"}""",
            )
        assertEquals(SankeyMode.SPENT, bad.mode)
        assertEquals(15, bad.topN)
        assertEquals(FlowSort.GLOBAL, bad.sort)
        assertEquals(FlowLayer.PAYEE to FlowLayer.CATEGORY, bad.layerFrom to bad.layerTo)
        assertEquals(flowJson("""{"mode":"static"}"""), bad.timeFrame)
        assertTrue(bad.conditions.isEmpty())

        val budgeted = meta("""{"mode":"budgeted","layerFrom":"payee","layerTo":"category","topNcategories":0.5}""")
        assertEquals(FlowLayer.INCOME_CATEGORY to FlowLayer.CATEGORY, budgeted.layerFrom to budgeted.layerTo)
        assertEquals(15, budgeted.topN)
        assertEquals(1000, meta("""{"topNcategories":5000,"layerFrom":"nowhere","timeFrame":"soon"}""").topN)
        assertEquals(FlowLayer.PAYEE, meta("""{"layerFrom":"nowhere","layerTo":"category"}""").layerFrom)
        assertEquals(FlowLayer.CATEGORY, meta("""{"layerFrom":"payee","layerTo":"nowhere"}""").layerTo)
    }

    @Test
    fun spentViewFlowsFromPayeesThroughAccountsIntoCategories() {
        val card =
            sankeyCard(meta("""{"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""), spentBudget, maxNodes = 20, LATEST)
        val flow = card.flow!!

        assertEquals(
            setOf(
                "payee:p_work>category:c_salary=300000",
                "category:c_salary>account:a1=300000",
                "payee:p_side>category:c_bonus=50000",
                "category:c_bonus>account:a1=54000",
                "account:a1>group:g_home=100000",
                "group:g_home>category:c_rent=100000",
                "account:a1>group:g_every=18000",
                "account:a2>group:g_every=99999",
                "group:g_every>category:c_food=114999",
                "group:g_every>category:c_fun=3000",
                "account:a1>c_salary__negative=1000",
                "c_rent__negative>account:a1=2500",
                "c_rent__no_payee>c_rent__negative=2500",
            ),
            flow.linkText(),
        )
        assertEquals("Shop", flow.node("c_salary__negative")?.name)
        assertTrue(flow.node("c_salary__negative")!!.negative)
        assertEquals(FlowNodeKind.NO_PAYEE, flow.node("c_rent__no_payee")?.kind)
        assertEquals("c_salary__negative", flow.column(FlowLayer.CATEGORY_GROUP).first())
        assertEquals(456499L, flow.total)
        assertEquals("2026-03" to "2026-03", card.startMonth to card.endMonth)
        assertEquals("2026-03-01" to "2026-03-31", card.fromDate to card.throughDate)
    }

    @Test
    fun groupedAccountsBecomeOneIncomeNode() {
        val card =
            sankeyCard(
                meta("""{"groupAccounts":true,"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )
        val flow = card.flow!!

        assertEquals(listOf("all_accounts"), flow.column(FlowLayer.ACCOUNT))
        assertEquals(FlowTone.HUB, flow.tone(flow.node("all_accounts")!!))
    }

    @Test
    fun layersAndFiltersNarrowTheCard() {
        val layers =
            sankeyCard(
                meta(
                    """{"layerFrom":"account","layerTo":"category_group","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}""",
                ),
                spentBudget,
                20,
                LATEST,
            ).flow!!
        assertEquals(setOf(FlowLayer.ACCOUNT, FlowLayer.CATEGORY_GROUP), layers.nodes.map { it.layer }.toSet())

        val filtered =
            sankeyCard(
                meta(
                    """{"conditions":[{"field":"account","op":"is","value":"a2"}],
                    "timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}""",
                ),
                spentBudget,
                20,
                LATEST,
            ).flow!!
        assertEquals(setOf("account:a2>group:g_every=99999", "group:g_every>category:c_food=99999"), filtered.linkText())
    }

    @Test
    fun aFilterTandemCantApplyLeavesTheCardUndrawn() {
        val card = sankeyCard(meta("""{"conditions":[{"field":"payee_name","op":"is","value":"x"}]}"""), spentBudget, 20, LATEST)

        assertNull(card.flow)
    }

    @Test
    fun budgetOrderSortsGroupsAsTheBudgetShowsThem() {
        val card =
            sankeyCard(
                meta("""{"categorySort":"budget-order","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )

        assertEquals(listOf("c_salary__negative", "group:g_home", "group:g_every"), card.flow!!.column(FlowLayer.CATEGORY_GROUP))
        assertEquals(
            listOf(
                "group:g_home",
                "category:c_rent",
                "group:g_every",
                "category:c_food",
                "category:c_fun",
                "group:g_inc",
                "category:c_salary",
            ),
            budgetOrder(spentBudget),
        )
        assertTrue(budgetOrder(flowBudget(MARCH)).isEmpty())
    }

    @Test
    fun budgetedViewFlowsFromIncomeThroughWhatWasBudgeted() {
        val card =
            sankeyCard(
                meta("""{"mode":"budgeted","timeFrame":{"start":"2026-02","end":"2026-03","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )
        val flow = card.flow!!

        assertEquals(
            setOf(
                "category:c_salary>available=600000",
                "available>budgeted=227000",
                "budgeted>group:g_home=200000",
                "group:g_home>category:c_rent=200000",
                "budgeted>group:g_every=30000",
                "group:g_every>category:c_food=30000",
                "from:c_fun>budgeted=3000",
                "available>to_budget=5000",
                "from_previous_month>available=500",
                "available>for_next_month=4000",
                "available>last_month_overspent=300",
            ),
            flow.linkText(),
        )
        assertEquals("2026-01", flow.node("from_previous_month")?.name)
        assertEquals("2026-04", flow.node("for_next_month")?.name)
        assertEquals(FlowNodeKind.TO_BUDGET, flow.node("to_budget")?.kind)
        assertEquals(listOf("from:c_fun", "available"), flow.column(FlowLayer.ACCOUNT))
        assertEquals(listOf("budgeted", "last_month_overspent", "for_next_month"), flow.column(FlowLayer.BUDGET))
        assertEquals(230000L, flow.value("budgeted"))
    }

    @Test
    fun budgetingMoreThanTheIncomeShowsOverbudgeted() {
        val card =
            sankeyCard(
                meta("""{"mode":"budgeted","timeFrame":{"start":"2026-01","end":"2026-01","mode":"static"}}"""),
                flowBudget(MARCH + SPENT_EXTRA + JANUARY, BUDGET_MONTHS),
                20,
                LATEST,
            )
        val flow = card.flow!!

        assertEquals(
            setOf(
                "budgeted>group:g_home=2000",
                "group:g_home>category:c_rent=2000",
                "to_budget>budgeted=2000",
                "available>for_next_month=2500",
            ),
            flow.linkText(),
        )
        assertEquals(FlowNodeKind.OVERBUDGETED, flow.node("to_budget")?.kind)
    }

    @Test
    fun budgetedViewKeepsOnlyCategoriesItsFiltersMatch() {
        val card =
            sankeyCard(
                meta(
                    """{"mode":"budgeted","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"},
                    "conditions":[{"field":"category","op":"is","value":"c_rent"},{"field":"amount","op":"gt","value":5}]}""",
                ),
                spentBudget,
                20,
                LATEST,
            )

        assertEquals(listOf("category:c_rent"), card.flow!!.column(FlowLayer.CATEGORY))
        assertTrue(card.flow.column(FlowLayer.INCOME_CATEGORY).none { it == "category:c_salary" })
    }

    @Test
    fun aFilterTandemDoesNotKnowLeavesNoFiguresWhereActualReadsIt() {
        fun links(
            mode: String,
            condition: String,
        ) = sankeyCard(meta("""{"mode":"$mode","conditions":[{$condition,"value":"x"}]}"""), spentBudget, 20, LATEST).flow?.links
        val newField = """"field":"account_group","op":"is""""
        val newOperator = """"field":"category","op":"soundsLike""""
        assertNull(links("spent", newField))
        assertNull(links("spent", newOperator))
        assertNull(links("budgeted", newOperator))
        val unfiltered = sankeyCard(meta("""{"mode":"budgeted"}"""), spentBudget, 20, LATEST)
        assertEquals(unfiltered.flow!!.links, links("budgeted", newField))
    }

    @Test
    fun monthsPastTheLatestTransactionShowItsMonthAsActualDoes() {
        val card =
            sankeyCard(
                meta("""{"mode":"budgeted","timeFrame":{"start":"2030-01","end":"2030-01","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )

        assertEquals(
            setOf(
                "category:c_salary>available=300000",
                "available>budgeted=110000",
                "budgeted>group:g_home=100000",
                "group:g_home>category:c_rent=100000",
                "budgeted>group:g_every=10000",
                "group:g_every>category:c_food=10000",
                "available>to_budget=5000",
                "from_previous_month>available=800",
                "available>for_next_month=4000",
                "available>last_month_overspent=100",
            ),
            card.flow!!.linkText(),
        )
        assertEquals("2030-01" to "2030-01", card.startMonth to card.endMonth)
        assertEquals("2026-03-01" to "2026-03-31", card.fromDate to card.throughDate)
    }

    @Test
    fun monthsBeforeTheFirstTransactionStartAtItsMonth() {
        val card =
            sankeyCard(
                meta("""{"mode":"budgeted","timeFrame":{"start":"2026-01","end":"2026-01","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )

        assertEquals("2026-02-01" to "2026-02-28", card.fromDate to card.throughDate)
        assertEquals(1000L, card.flow!!.value("to_budget"))
        assertEquals(120000L, card.flow.value("budgeted"))
    }

    @Test
    fun aBudgetWithoutItsMonthsDrawsNothing() {
        val card =
            sankeyCard(
                meta("""{"mode":"budgeted","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""),
                flowBudget(MARCH),
                20,
                LATEST,
            )

        assertTrue(card.flow!!.nodes.isEmpty())
    }

    @Test
    fun theSmallerOfTheCardsLimitAndTheRoomDecidesTheColumnSize() {
        val card =
            sankeyCard(
                meta("""{"topNcategories":2,"categorySort":"global","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""),
                spentBudget,
                20,
                LATEST,
            )

        assertEquals(listOf("category:c_food", "category__other"), card.flow!!.column(FlowLayer.CATEGORY))
    }
}

private val LATEST = ActualRelease.ACTUAL_26_12

private val JANUARY = listOf("""{"id":"j1","account":"a1","amount":-100,"date":"2026-01-15","category":"c_fun"}""")
