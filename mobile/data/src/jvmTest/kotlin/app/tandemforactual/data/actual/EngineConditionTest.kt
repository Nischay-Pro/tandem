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
            )

        assertTrue(condition.matches(mapOf("notes" to "Lunch #Food")))
        assertFalse(condition.matches(mapOf("notes" to "Lunch #snack")))
        assertTrue(condition.matches(mapOf("notes" to "#food\uFEFFlunch")))
        assertFalse(condition.matches(mapOf("notes" to "#food\u0085")))
    }
}
