package app.tandemforactual.data.flow

import app.tandemforactual.data.formula.FormulaBudget
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal fun flowJson(text: String) = Json.parseToJsonElement(text) as JsonObject

private val CATEGORIES =
    listOf(
        """{"id":"c_rent","name":"Rent","group_id":"g_home"}""",
        """{"id":"c_food","name":"Food","group_id":"g_every"}""",
        """{"id":"c_fun","name":"Fun","group_id":"g_every"}""",
        """{"id":"c_salary","name":"Salary","group_id":"g_inc","is_income":true}""",
        """{"id":"c_bonus","name":"Bonus","group_id":"g_inc","is_income":true}""",
        """{"name":"No id"}""",
    ).map(::flowJson)

internal val GROUPS =
    listOf(
        """{"id":"g_home","name":"Home"}""",
        """{"id":"g_every","name":"Everyday"}""",
        """{"id":"g_inc","name":"Income","is_income":true}""",
    ).map(::flowJson)

private val PAYEES =
    listOf(
        """{"id":"p_work","name":"Work"}""",
        """{"id":"p_side","name":"Side gig"}""",
        """{"id":"p_shop","name":"Shop"}""",
    ).map(::flowJson)

private val ACCOUNTS =
    listOf("""{"id":"a1","name":"Checking","offbudget":false}""", """{"id":"a2","name":"Brokerage","offbudget":true}""").map(::flowJson)

/** March 2026: $3,570 in, $1,180 out on budget, plus transactions every report leaves out. */
internal val MARCH =
    listOf(
        """{"id":"t1","account":"a1","amount":300000,"date":"2026-03-01","payee":"p_work","category":"c_salary"}""",
        """{"id":"t2","account":"a1","amount":50000,"date":"2026-03-05","payee":"p_side","category":"c_bonus"}""",
        """{"id":"t3","account":"a1","amount":-100000,"date":"2026-03-02","payee":"p_shop","category":"c_rent"}""",
        """{"id":"t4","account":"a1","amount":-20000,"date":"2026-03-03","payee":"p_shop","category":"c_food"}""",
        """{"id":"t5","account":"a1","amount":5000,"date":"2026-03-04","payee":"p_shop","category":"c_food"}""",
        """{"id":"t6","account":"a1","amount":-3000,"date":"2026-03-06","category":"c_fun"}""",
        """{"id":"t7","account":"a2","amount":-99999,"date":"2026-03-06","category":"c_food"}""",
        """{"id":"t8","account":"a1","amount":7000,"date":"2026-03-07"}""",
        """{"id":"t9","account":"a1","amount":-40000,"date":"2026-03-08","transfer_id":"x"}""",
        """{"id":"t10","account":"a1","amount":-1000,"date":"2026-02-28","category":"c_food"}""",
        """{"id":"t11","account":"a1","amount":-5555,"date":"2026-03-09","category":"c_food","isParent":true}""",
        """{"id":"t12","account":"a1","amount":-2000,"date":"2026-03-09"}""",
        """{"id":"t13","account":"a1","amount":-500,"date":"2026-03-09","category":"c_gone"}""",
    )

/** Categories the counting rules decide on: one in an income group, one with a numeric flag and Starting Balances. */
internal val INCOME_RULE_CATEGORIES =
    listOf(
        """{"id":"c_group_income","name":"Interest","group_id":"g_inc"}""",
        """{"id":"c_numeric","name":"Refunds in","group_id":"g_home","is_income":1}""",
        """{"id":"c_start","name":"Starting Balances","group_id":"g_inc","is_income":true}""",
    )

/** March income the counting rules decide: an income group's category, a numeric flag and a starting balance. */
internal val INCOME_GROUP_EXTRA =
    listOf(
        """{"id":"i1","account":"a1","amount":4000,"date":"2026-03-15","payee":"p_work","category":"c_group_income"}""",
        """{"id":"i2","account":"a1","amount":1500,"date":"2026-03-16","category":"c_numeric"}""",
        """{"id":"i3","account":"a1","amount":100000,"date":"2026-03-01","category":"c_start"}""",
    )

/** Extra March transactions the Spent view draws on its own: a reversed paycheck, a refund and income with no payee. */
internal val SPENT_EXTRA =
    listOf(
        """{"id":"s1","account":"a1","amount":-1000,"date":"2026-03-10","payee":"p_shop","category":"c_salary"}""",
        """{"id":"s2","account":"a1","amount":2500,"date":"2026-03-11","category":"c_rent"}""",
        """{"id":"s3","account":"a1","amount":4000,"date":"2026-03-12","category":"c_bonus"}""",
        """{"id":"s4","account":"a9","amount":-500,"date":"2026-03-13","category":"c_food"}""",
        """{"id":"s5","amount":-700,"date":"2026-03-14","category":"c_food"}""",
    )

internal val BUDGET_MONTHS =
    listOf(
        """{"month":"2026-01","toBudget":-2000,"fromLastMonth":0,"lastMonthOverspent":0,
            "categoryGroups":[{"id":"g_home","name":"Home","categories":[{"id":"c_rent","name":"Rent","budgeted":2000}]}]}""",
        """{"month":"2026-02","toBudget":1000,"fromLastMonth":500,"lastMonthOverspent":-200,"categoryGroups":[
            {"id":"g_home","name":"Home","is_income":false,"categories":[{"id":"c_rent","name":"Rent","budgeted":100000}]},
            {"id":"g_every","name":"Everyday","is_income":false,"categories":[
                {"id":"c_food","name":"Food","budgeted":20000},{"id":"c_fun","name":"Fun","budgeted":-3000}]},
            {"id":"g_inc","name":"Income","is_income":true,"categories":[
                {"id":"c_salary","name":"Salary","received":300000},{"id":"c_bonus","name":"Bonus","received":0}]}]}""",
        """{"month":"2026-03","toBudget":5000,"fromLastMonth":800,"lastMonthOverspent":-100,"categoryGroups":[
            {"id":"g_home","name":"Home","categories":[{"id":"c_rent","name":"Rent","budgeted":100000}]},
            {"id":"g_every","name":"Everyday","categories":[{"id":"c_food","name":"Food","budgeted":10000},
                {"id":"c_fun","name":"Fun","budgeted":0}]},
            {"id":"g_inc","name":"Income","is_income":true,"categories":[{"id":"c_salary","name":"Salary","received":300000}]}]}""",
        """{"month":"2026-04","fromLastMonth":9000}""",
    )

internal fun flowBudget(
    transactions: List<String>,
    months: List<String> = emptyList(),
    extraCategories: List<String> = emptyList(),
) = FormulaBudget(
    transactions.map(::flowJson),
    CATEGORIES + extraCategories.map(::flowJson),
    GROUPS,
    PAYEES,
    ACCOUNTS,
    months.map(::flowJson),
    today = "2026-03-20",
)

internal fun testNode(
    id: String,
    kind: FlowNodeKind,
    layer: FlowLayer,
    recordId: String? = null,
    negative: Boolean = false,
    colorKey: String? = null,
) = FlowNode(id, kind, layer, id, recordId, negative, colorKey, emptyList())

/** The flow's links, each written `from>to=amount`, for comparing whole flows at a glance. */
internal fun MoneyFlow.linkText(): Set<String> = links.map { "${it.from}>${it.to}=${it.amount}" }.toSet()

internal fun MoneyFlow.column(layer: FlowLayer): List<String> = nodes.filter { it.layer == layer }.map { it.id }

/** Each link of [this] given one transaction of its whole amount, named after its two ends. */
internal fun MoneyFlow.withLinkEntries(): MoneyFlow {
    val graph = FlowGraph()
    nodes.forEach(graph::add)
    links.forEach { graph.link(it.from, it.to, it.amount, listOf(FlowEntry("${it.from}>${it.to}", it.amount))) }
    return graph.toFlow()
}

/** Every amount [flow] offers transactions for is exactly what those transactions of [budget] add up to. */
internal fun assertDrillsAddUp(
    flow: MoneyFlow,
    budget: FormulaBudget,
) {
    val amounts = budget.transactions.associate { it.id to it.amount }

    fun check(
        drill: FlowDrill?,
        amount: Long,
        what: String,
    ) {
        if (drill == null) return
        assertEquals(drill.ids.size, drill.ids.toSet().size, "$what lists a transaction twice")
        assertEquals(amount, abs(drill.ids.sumOf { amounts.getValue(it) }), what)
    }
    flow.nodes.forEach { check(flow.drill(it), flow.value(it.id), it.id) }
    flow.links.forEach { check(flow.drill(it), it.amount, "${it.from}>${it.to}") }
    flow.sides.forEach { (id, side) ->
        check(side.intoDrill, side.into, "$id in")
        check(side.outDrill, side.out, "$id out")
    }
}
