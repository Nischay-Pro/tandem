package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Sankey cards checked against the graphs Actual 27.1's own Sankey code builds from the same budgets, recorded by
 * `scripts/actual-fixtures/generate-sankey.mjs`.
 */
class SankeyGroupingTest {
    private val fixture = flowJson(checkNotNull(javaClass.getResource("/actual/sankey/v27.1.0.json")).readText())

    private fun budget(name: String): FormulaBudget {
        val budgets = fixture.getValue("budgets").jsonObject
        val records = budgets.getValue(name).jsonObject

        fun list(key: String) = records.getValue(key).jsonArray.map { it.jsonObject }
        return FormulaBudget(
            list("transactions"),
            list("categories"),
            list("groups"),
            list("payees"),
            list("accounts"),
            list("months"),
            today = fixture.getValue("today").jsonPrimitive.content,
        )
    }

    private fun card(
        meta: String,
        release: ActualRelease = ActualRelease.ACTUAL_27_1,
    ) = sankeyCard(sankeyCardMeta(flowJson(meta)), budget("household"), NO_LIMIT, release)

    @Test
    fun cardsDrawWhatActualDraws() {
        val cases = fixture.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 14)
        cases.forEach { case ->
            val name = case.getValue("name").jsonPrimitive.content
            val meta = sankeyCardMeta(case.getValue("meta").jsonObject)
            val budget = budget(case.getValue("budget").jsonPrimitive.content)
            val card = sankeyCard(meta, budget, case.getValue("maxNodes").jsonPrimitive.int, ActualRelease.ACTUAL_27_1)
            val flow = card.flow!!

            assertEquals(case.texts("links"), flow.linkText(), name)
            assertEquals(case.texts("shares"), flow.nodes.map { "${it.id} ${percent(flow.shares.getValue(it.id))}" }.toSet(), name)
            assertTrue(card.groupedByShare, name)
        }
    }

    @Test
    fun anOtherHoldingIncomeWithoutAPayeeOpensTheRest() {
        val flow = card("""{$MARCH_FRAME_FIELD,"categoryPercentage":5}""").flow!!
        val other = flow.node("payee__other")!!
        val filter = flow.filters(other)!!.single()

        assertEquals(FlowFilterField.PAYEE, filter.field)
        assertEquals(listOf("p_bank", "p_gran"), filter.ids.filter { it == "p_bank" || it == "p_gran" }.sorted())
        assertTrue(flow.links.any { it.from == other.id && it.to == "income_category__other" })
        assertTrue(other.parts.any { it.kind == FlowNodeKind.NO_PAYEE })
        assertEquals(other.parts.mapNotNull { it.recordId }, filter.ids)
    }

    @Test
    fun eachReleaseReadsItsOwnSettingOfASavedCard() {
        fun share(saved: String) = sankeyCardMeta(flowJson(saved)).groupBelow

        assertEquals(1.0, share("{}"))
        assertEquals(1.0, share("""{$SHOW_UP_TO_TEN}"""))
        assertEquals(100.0, share("""{"topNcategories":100000}"""))
        assertEquals(2.5, share("""{"topNcategories":100000,"categoryPercentage":2.5}"""))
        assertEquals(1.0, share("""{"categoryPercentage":"5"}"""))

        val older = card("""{$MARCH_FRAME_FIELD,$SHOW_UP_TO_TEN}""", ActualRelease.ACTUAL_26_12)
        val saved = card("""{$MARCH_FRAME_FIELD,$SHOW_UP_TO_TEN,"categoryPercentage":100}""", ActualRelease.ACTUAL_26_12)
        assertEquals(older.flow!!.linkText(), saved.flow!!.linkText())
        assertFalse(saved.groupedByShare)
    }

    private fun JsonObject.texts(key: String) = (getValue(key) as JsonArray).map { (it as JsonPrimitive).content }.toSet()

    private fun percent(share: Double): String {
        val tenths = (share * TENTHS_OF_PERCENT).roundToInt()
        val sign = if (tenths < 0) "-" else ""
        return "$sign${abs(tenths) / 10}.${abs(tenths) % 10}%"
    }
}

private const val NO_LIMIT = 100
private const val TENTHS_OF_PERCENT = 1000
private const val MARCH_FRAME_FIELD = """"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}"""
private const val SHOW_UP_TO_TEN = """"topNcategories":10"""
