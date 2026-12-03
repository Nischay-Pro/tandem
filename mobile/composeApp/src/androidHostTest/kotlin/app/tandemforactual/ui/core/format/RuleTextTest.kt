package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class RuleTextTest {
    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)

    @Test
    fun amountsReadAsMoneyAndRangesAsTwoAmounts() {
        val text =
            ruleText(
                rule(
                    """
                    {"conditions":[
                      {"field":"amount","op":"is","value":-1250},
                      {"field":"amount","op":"isbetween","value":{"num1":1000,"num2":5000},"options":{"outflow":true}},
                      {"field":"payee","op":"oneOf","value":["p1","p2"]},
                      {"field":"notes","op":"contains","value":"1250"}
                    ],
                    "actions":[{"field":"amount","op":"set","value":300},{"field":"payee","op":"set","value":"p1"}]}
                    """,
                ),
                mapOf("payee" to mapOf("p1" to "Corner Cafe", "p2" to "Bakery")),
                usd,
            )

        assertEquals(
            "Amount is -$12.50 · Money out is between $10.00 and $50.00 · Payee is one of Corner Cafe, Bakery · Notes contains 1250",
            text.conditions,
        )
        assertEquals("Set amount to $3.00 · Set payee to Corner Cafe", text.actions)
    }

    @Test
    fun unknownObjectValuesAndMissingValuesStayReadable() {
        val text =
            ruleText(
                rule("""{"conditions":[{"field":"amount","op":"isbetween","value":{"low":1}},{"field":"notes","op":"is"}]}"""),
                emptyMap(),
                usd,
            )

        assertEquals("Amount is between {\"low\":1} · Notes is", text.conditions)
        assertEquals("No actions", text.actions)
    }

    private fun rule(json: String): JsonObject = Json.parseToJsonElement(json.trimIndent()).jsonObject
}
