package app.tandemforactual.data.json

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class JsonNumbersTest {
    @Test
    fun numbersReadAsTheLibraryReadsThem() {
        for (value in listOf(JsonPrimitive(8), JsonPrimitive("8"), JsonPrimitive("\"8\""))) {
            assertEquals(8L, value.longOrNull)
            assertEquals(8, value.intOrNull)
            assertEquals(8L, value.long)
            assertEquals(8, value.int)
        }
        assertNull(JsonNull.longOrNull)
        assertNull(JsonPrimitive("Groceries").intOrNull)
        assertNull(JsonPrimitive(Long.MAX_VALUE).intOrNull)
    }

    @Test
    fun textWithAnUnclosedQuoteIsNotANumber() {
        for (text in listOf("\"8", "\"-8", "\"1e2", " \"8", "\"", "8\"")) {
            val value = JsonPrimitive(text)
            assertNull(value.longOrNull, text)
            assertNull(value.intOrNull, text)
            assertFailsWith<NumberFormatException>(text) { value.long }
            assertFailsWith<NumberFormatException>(text) { value.int }
        }
    }
}
