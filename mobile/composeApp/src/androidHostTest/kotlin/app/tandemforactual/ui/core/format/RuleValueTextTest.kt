package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_and
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class RuleValueTextTest {
    private val values = RuleValueText(mapOf("payee" to mapOf("p1" to "Grocer")), null)

    @Test
    fun aRangeReadsAsBothEnds() {
        val range =
            buildJsonObject {
                put("num1", JsonPrimitive("1"))
                put("num2", JsonPrimitive("5"))
            }
        assertEquals(uiText(Res.string.session_list_and, "1", "5"), values.text("notes", range))
    }

    @Test
    fun anUnknownObjectShowsNoValueInsteadOfRawJson() {
        assertNull(values.text("payee", buildJsonObject { put("custom", JsonPrimitive("x")) }))
        assertEquals("Grocer".asUiText(), values.text("payee", JsonPrimitive("p1")))
    }
}
