package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Budgets made with Actual's own API, each card's chart and count worked out by Actual's own forecast and chart code, as
 * that release does it: the same card over the same records must come out the same here.
 */
class BalanceForecastParityTest {
    @Test
    fun cardsMatchActual2611() = assertParity("v26.11.0", ActualRelease.ACTUAL_26_11)

    @Test
    fun cardsMatchActual2612() = assertParity("v26.12.0", ActualRelease.ACTUAL_26_12)

    private fun assertParity(
        version: String,
        release: ActualRelease,
    ) {
        val fixture = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/actual/balance-forecast/$version.json")).readText())
        val today = fixture.jsonObject.text("today")
        val records = Records(fixture.jsonObject.getValue("records"))
        val budget = records.budget(today)
        val cards = BalanceForecastCards(release, trackingBudget = false, records.bodies("schedule"), records.bodies("rule"))
        val cases =
            fixture.jsonObject
                .getValue("cases")
                .jsonArray
                .map { it.jsonObject }
        assertTrue(cases.size >= 8)
        cases.forEach { case ->
            val name = case.text("name")
            val card = cards.card(balanceForecastCardMeta(meta(case)), budget, USD)
            assertChart(case, card, name)
            assertEquals(case.getValue("count").jsonPrimitive.long, card.scheduled.toLong(), name)
        }
        val tracking = fixture.jsonObject.getValue("tracking").jsonObject
        val frame = mapOf("start" to tracking.getValue("start"), "end" to tracking.getValue("end"), "mode" to JsonPrimitive("static"))
        val saved = JsonObject(mapOf("source" to JsonPrimitive("tracking-budget"), "timeFrame" to JsonObject(frame)))
        val plans = Records(tracking.getValue("records")).budget(today)
        val card =
            BalanceForecastCards(
                release,
                trackingBudget = true,
                emptyList(),
                emptyList(),
            ).card(balanceForecastCardMeta(saved), plans, USD)
        assertTrue(card.trackingBudget)
        assertChart(tracking, card, "tracking")
    }

    private fun assertChart(
        case: JsonObject,
        card: BalanceForecastCardData,
        name: String,
    ) {
        val chart = case.getValue("chart").jsonArray.map { it.jsonArray }
        assertEquals(chart.map { it[0].jsonPrimitive.content }, card.dates, name)
        assertEquals(chart.map { it[1].jsonPrimitive.long }, card.lines.single().values, name)
    }

    private fun meta(case: JsonObject): JsonObject {
        val saved = case.getValue("meta").jsonObject
        val granularity = "granularity" to case.getValue("granularity")
        if ("monthsFromToday" in saved) return JsonObject(saved + granularity)
        val timeFrame =
            JsonObject(mapOf("start" to case.getValue("start"), "end" to case.getValue("end"), "mode" to JsonPrimitive("static")))
        return JsonObject(saved + granularity + ("timeFrame" to timeFrame))
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private class Records(
        records: JsonElement,
    ) {
        private val all = records.jsonArray.map { it.jsonObject }

        fun bodies(type: String) = all.filter { it.getValue("type").jsonPrimitive.content == type }.map { it.getValue("body").jsonObject }

        fun budget(today: String) =
            FormulaBudget(
                bodies("transaction"),
                bodies("category"),
                bodies("category-group"),
                bodies("payee"),
                bodies("account"),
                bodies("budget-month"),
                today,
            )
    }

    private companion object {
        val USD = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())
    }
}
