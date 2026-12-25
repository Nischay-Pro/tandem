package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class EngineConditionTest {
    @Test
    fun anyTagMatchesWhenTheNotesHoldOneOfTheTags() {
        val condition =
            EngineCondition.parse(
                Json.parseToJsonElement("""{"type":"string","op":"hasAnyTag","field":"notes","value":"#drink #food"}""").jsonObject,
                null,
            )

        assertTrue(condition.matches(mapOf("notes" to "Lunch #Food")))
        assertFalse(condition.matches(mapOf("notes" to "Lunch #snack")))
        assertTrue(condition.matches(mapOf("notes" to "#food\uFEFFlunch")))
        assertFalse(condition.matches(mapOf("notes" to "#food\u0085")))
    }

    private fun condition(json: String) = EngineCondition.parse(Json.parseToJsonElement(json).jsonObject, null)

    @Test
    fun allTagsNeedsEveryTagWholeInTheNotes() {
        val condition = condition("""{"type":"string","op":"hasTags","field":"notes","value":"food #DRINK"}""")

        assertTrue(condition.matches(mapOf("notes" to "Lunch #Food #drink")))
        assertFalse(condition.matches(mapOf("notes" to "Lunch #food")))
        assertFalse(condition.matches(mapOf("notes" to "#foodie #drink")))
        assertFalse(condition.matches(mapOf("notes" to "##food #drink")))
        assertFalse(condition.matches(mapOf("notes" to null)))
        assertTrue(condition("""{"type":"string","op":"hasTags","field":"notes","value":"###"}""").matches(mapOf("notes" to "x")))
    }

    @Test
    fun budgetComparisonsLookAtTheTransactionsAccount() {
        val onBudget = condition("""{"type":"id","op":"onBudget","field":"account","value":null}""")
        val offBudget = condition("""{"type":"id","op":"offBudget","field":"account","value":"a1"}""")
        val inBudget = mapOf("account" to "a1", "_account" to mapOf("offbudget" to 0L))
        val outside = mapOf("account" to "a2", "_account" to mapOf("offbudget" to 1L))

        assertTrue(onBudget.matches(inBudget))
        assertFalse(onBudget.matches(outside))
        assertTrue(offBudget.matches(outside))
        assertFalse(offBudget.matches(inBudget))
        assertFalse(onBudget.matches(mapOf("account" to "a1")))
        assertFalse(offBudget.matches(mapOf("notes" to "x")))
    }
}
