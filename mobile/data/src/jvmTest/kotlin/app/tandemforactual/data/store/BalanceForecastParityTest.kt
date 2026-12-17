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
        val fixture =
            Json
                .parseToJsonElement(
                    checkNotNull(javaClass.getResource("/actual/balance-forecast/$version.json")).readText(),
                ).jsonObject
        val records = fixture.getValue("records").jsonArray.map { it.jsonObject }

        fun bodies(type: String) =
            records.filter { it.getValue("type").jsonPrimitive.content == type }.map { it.getValue("body").jsonObject }

        val budget =
            FormulaBudget(
                bodies("transaction"),
                bodies("category"),
                bodies("category-group"),
                bodies("payee"),
                bodies("account"),
                emptyList(),
                fixture.getValue("today").jsonPrimitive.content,
            )
        val cards = BalanceForecastCards(release, trackingBudget = false, bodies("schedule"), bodies("rule"))
        val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())
        val cases = fixture.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 8)
        cases.forEach { case ->
            val name = case.getValue("name").jsonPrimitive.content
            val card = cards.card(balanceForecastCardMeta(meta(case)), budget, usd)
            val chart = case.getValue("chart").jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.long }
            assertEquals(chart.map { it.first }, card.dates, name)
            assertEquals(chart.map { it.second }, card.lines.single().values, name)
            assertEquals(
                case
                    .getValue("count")
                    .jsonPrimitive.long
                    .toInt(),
                card.scheduled,
                name,
            )
        }
    }

    private companion object {
        val USD = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())
    }

    private fun meta(case: JsonObject): JsonObject {
        val saved = case.getValue("meta").jsonObject
        val granularity = "granularity" to case.getValue("granularity")
        if ("monthsFromToday" in saved) return JsonObject(saved + granularity)
        val timeFrame =
            JsonObject(mapOf("start" to case.getValue("start"), "end" to case.getValue("end"), "mode" to JsonPrimitive("static")))
        return JsonObject(saved + granularity + ("timeFrame" to timeFrame))
    }
}
