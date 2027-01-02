package app.tandemforactual.data.flow

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyFlowTest {
    private val pay = testNode("pay", FlowNodeKind.PAYEE, FlowLayer.PAYEE, recordId = "p1")
    private val salary = testNode("salary", FlowNodeKind.INCOME_CATEGORY, FlowLayer.INCOME_CATEGORY, recordId = "c1")
    private val bank = testNode("bank", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT, recordId = "a1", colorKey = "account:a1")
    private val hub = testNode("hub", FlowNodeKind.INCOME, FlowLayer.BUDGET)
    private val home = testNode("home", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP, recordId = "g1", colorKey = "group:g1")
    private val rent = testNode("rent", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, recordId = "c2", colorKey = "group:g1")
    private val saved = testNode("saved", FlowNodeKind.SAVED, FlowLayer.CATEGORY_GROUP)
    private val back = testNode("back", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY_GROUP, recordId = "c1", negative = true)
    private val other = testNode("other", FlowNodeKind.OTHER, FlowLayer.CATEGORY)
    private val noRecord = testNode("orphan", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)
    private val flow =
        MoneyFlow(
            listOf(pay, salary, bank, hub, home, rent, saved, back, other, noRecord),
            listOf(
                FlowLink("pay", "salary", 100),
                FlowLink("salary", "bank", 100),
                FlowLink("bank", "hub", 90),
                FlowLink("bank", "back", 10),
                FlowLink("hub", "home", 60),
                FlowLink("hub", "saved", 30),
                FlowLink("home", "rent", 50),
                FlowLink("home", "other", 10),
            ),
        )

    @Test
    fun nodesAreAsBigAsTheLargerOfWhatComesInAndGoesOut() {
        assertEquals(100L, flow.value("bank"))
        assertEquals(60L, flow.value("home"))
        assertEquals(0L, flow.value("orphan"))
        assertEquals(100L, flow.total)
        assertEquals(pay, flow.node("pay"))
        assertNull(flow.node("missing"))
    }

    @Test
    fun tonesFollowWhatEachNodeIs() {
        assertEquals(FlowTone.INCOME, flow.tone(pay))
        assertEquals(FlowTone.SERIES, flow.tone(bank))
        assertEquals(FlowTone.HUB, flow.tone(hub))
        assertEquals(FlowTone.SAVED, flow.tone(saved))
        assertEquals(FlowTone.NEGATIVE, flow.tone(back))
        assertEquals(FlowTone.OTHER, flow.tone(other))
        assertEquals(0, flow.colorIndex(bank))
        assertEquals(1, flow.colorIndex(rent))
        assertEquals(0, flow.colorIndex(hub))
    }

    @Test
    fun nodesAndBandsOpenTheTransactionsThatAddUpToThem() {
        val whole = flow.withLinkEntries()

        assertEquals(listOf("pay>salary"), whole.drill(pay)?.ids)
        assertEquals(listOf("pay>salary"), whole.drill(salary)?.ids)
        assertEquals(listOf("salary>bank"), whole.drill(bank)?.ids)
        assertEquals("bank", whole.drill(bank)?.name)
        assertEquals(listOf("hub>home"), whole.drill(home)?.ids)
        assertEquals(listOf("bank>hub"), whole.drill(FlowLink("bank", "hub", 90))?.ids)
        assertNull(whole.drill(noRecord))
        assertNull(whole.drill(FlowLink("bank", "hub", 89)))
        assertNull(whole.drill(FlowLink("hub", "hub", 1)))
        assertNull(flow.drill(pay))
    }

    @Test
    fun severalLinksTogetherOpenTheTransactionsBehindThem() {
        val whole = flow.withLinkEntries()
        val spent = listOf(FlowLink("hub", "home", 60), FlowLink("hub", "saved", 30))

        val drill = whole.drill(spent, 90)
        assertEquals(listOf("hub>home", "hub>saved"), drill?.ids)
        assertEquals("", drill?.name)
        assertEquals("Spending", whole.drill(spent, 90, name = "Spending")?.name)
        assertEquals(listOf("hub>home", "hub>saved"), whole.drill(spent, 90, side = FlowEntries::received)?.ids)
        assertNull(whole.drill(spent, 89))
    }

    @Test
    fun aTransactionWithoutAnIdOpensNothing() {
        val graph = FlowGraph()
        graph.link(graph.add(pay), graph.add(bank), 5, listOf(FlowEntry(null, 2), FlowEntry("t", 3)))

        assertNull(graph.toFlow().drill(pay))
    }

    @Test
    fun anAccountsMoneyInAndOutEachOpenTheirOwnTransactions() {
        val graph = FlowGraph()
        val from = graph.add(salary)
        val account = graph.add(bank)
        graph.link(from, account, 100, listOf(FlowEntry("pay", 100)))
        graph.link(account, graph.add(rent), 70, listOf(FlowEntry("rent", -80), FlowEntry("refund", 10)))
        val side =
            graph
                .toFlow()
                .withAccountSides()
                .sides
                .getValue("bank")

        assertEquals(100L, side.into)
        assertEquals(70L, side.out)
        assertEquals(listOf("pay"), side.intoDrill?.ids)
        assertEquals(listOf("rent", "refund"), side.outDrill?.ids)
    }

    @Test
    fun anOtherNodeOpensEveryTransactionFoldedIntoIt() {
        val graph = FlowGraph()
        val group = graph.add(home)
        graph.link(group, graph.add(rent), 5, listOf(FlowEntry("a", -5)))
        graph.link(group, graph.add(noRecord), 4, listOf(FlowEntry("b", -4)))
        graph.groupOther(0, perGroup = false)
        val folded = graph.toFlow()

        assertEquals(setOf("a", "b"), folded.drill(folded.node("category__other")!!)?.ids?.toSet())
        assertEquals(
            "rent, orphan".split(", ").toSet(),
            folded
                .drill(folded.node("category__other")!!)
                ?.name
                ?.split(", ")
                ?.toSet(),
        )
    }

    @Test
    fun othersAreKeptPerGroupOrPerColumn() {
        fun graph() =
            FlowGraph().apply {
                val g1 = add(testNode("g1", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP))
                val g2 = add(testNode("g2", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP))
                link(g1, add(testNode("a", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 30)
                link(g1, add(testNode("b", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 20)
                link(g1, add(testNode("c", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 10)
                link(g2, add(testNode("d", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 5)
                link(g2, add(testNode("neg", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, negative = true)), 1)
                val ic = add(testNode("ic", FlowNodeKind.INCOME_CATEGORY, FlowLayer.INCOME_CATEGORY))
                link(add(testNode("p1", FlowNodeKind.PAYEE, FlowLayer.PAYEE)), ic, 40)
                link(add(testNode("p2", FlowNodeKind.PAYEE, FlowLayer.PAYEE)), ic, 25)
                link(ic, g1, 60)
                link(ic, g2, 6)
            }

        val perGroup = graph().apply { groupOther(2, perGroup = true) }.toFlow()
        assertEquals(listOf("g1__other", "g2__other", "neg"), perGroup.column(FlowLayer.CATEGORY))
        assertEquals(listOf("p1", "p2"), perGroup.column(FlowLayer.PAYEE))
        assertEquals(60L, perGroup.value("g1__other"))
        val payees = graph().apply { groupOther(1, perGroup = true) }.toFlow()
        assertEquals(listOf("ic__other"), payees.column(FlowLayer.PAYEE))
        assertEquals(listOf("p2", "p1"), payees.node("ic__other")!!.parts.map { it.name })

        val global = graph().apply { groupOther(2, perGroup = false) }.toFlow()
        assertEquals(listOf("a", "category__other", "neg"), global.column(FlowLayer.CATEGORY))
        assertEquals(listOf("d", "c", "b"), global.node("category__other")!!.parts.map { it.name })
        assertEquals(
            setOf("g1>a=30", "g1>category__other=30", "g2>category__other=5", "g2>neg=1"),
            global
                .linkText()
                .filter {
                    ">" in it &&
                        it.startsWith("g")
                }.toSet(),
        )
    }

    @Test
    fun columnsAreSortedByValueByGroupOrByBudgetOrder() {
        fun graph() =
            FlowGraph().apply {
                val hub = add(testNode("hub", FlowNodeKind.BUDGETED, FlowLayer.BUDGET))
                val g1 = add(testNode("g1", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP))
                val g2 = add(testNode("g2", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP))
                link(hub, g1, 10)
                link(hub, g2, 50)
                link(g1, add(testNode("small", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 10)
                link(g2, add(testNode("big", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 30)
                link(g2, add(testNode("mid", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), 20)
                link(add(testNode("orphan", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY)), hub, 99)
                link(hub, add(testNode("next", FlowNodeKind.FOR_MONTH, FlowLayer.BUDGET)), 1)
                link(hub, add(testNode("over", FlowNodeKind.OVERSPENT, FlowLayer.BUDGET)), 1)
                link(add(testNode("prev", FlowNodeKind.FROM_MONTH, FlowLayer.BUDGET)), hub, 1)
                link(hub, add(testNode("left", FlowNodeKind.TO_BUDGET, FlowLayer.CATEGORY_GROUP)), 70)
                link(add(testNode("neg", FlowNodeKind.OVERBUDGETED, FlowLayer.CATEGORY_GROUP, negative = true)), hub, 1)
            }

        val global = graph().apply { sort(FlowSort.GLOBAL, emptyList()) }.toFlow()
        assertEquals(listOf("neg", "g2", "g1", "left"), global.column(FlowLayer.CATEGORY_GROUP))
        assertEquals(listOf("orphan", "big", "mid", "small"), global.column(FlowLayer.CATEGORY))
        assertEquals(listOf("hub", "over", "next", "prev"), global.column(FlowLayer.BUDGET))

        val perGroup = graph().apply { sort(FlowSort.PER_GROUP, emptyList()) }.toFlow()
        assertEquals(listOf("big", "mid", "small", "orphan"), perGroup.column(FlowLayer.CATEGORY))

        val budgetOrder = graph().apply { sort(FlowSort.BUDGET_ORDER, listOf("g1", "small", "g2", "mid", "big")) }.toFlow()
        assertEquals(listOf("neg", "g1", "g2", "left"), budgetOrder.column(FlowLayer.CATEGORY_GROUP))
        assertEquals(listOf("small", "mid", "big", "orphan"), budgetOrder.column(FlowLayer.CATEGORY))
    }

    @Test
    fun keepingLayersDropsTheRestAndTheirLinks() {
        val graph =
            FlowGraph().apply {
                val a = add(testNode("a", FlowNodeKind.PAYEE, FlowLayer.PAYEE))
                val b = add(testNode("b", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT))
                val c = add(testNode("c", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY))
                add(testNode("lonely", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT))
                link(a, b, 5)
                link(b, c, 5)
                link(b, c, -5)
                link(a, c, 0)
            }
        graph.keepLayers(FlowLayer.PAYEE, FlowLayer.ACCOUNT)
        val flow = graph.toFlow()

        assertEquals(listOf("a", "b"), flow.nodes.map { it.id })
        assertEquals(setOf("a>b=5"), flow.linkText())
    }
}
