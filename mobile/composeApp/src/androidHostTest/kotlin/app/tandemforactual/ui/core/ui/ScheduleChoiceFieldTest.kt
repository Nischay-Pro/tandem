package app.tandemforactual.ui.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleChoiceFieldTest {
    @Test
    fun searchKeepsChoicesWhoseNameHoldsTheTextIgnoringCase() {
        val options = listOf("a" to "Checking", "b" to "Credit card", "c" to "Savings")
        assertEquals(options, filterChoices(options, "  "))
        assertEquals(listOf("a" to "Checking", "b" to "Credit card"), filterChoices(options, "c"))
        assertEquals(listOf("c" to "Savings"), filterChoices(options, " SAV "))
        assertEquals(emptyList(), filterChoices(options, "loan"))
        assertEquals(listOf("d" to "Café Ñandú"), filterChoices(options + ("d" to "Café Ñandú"), "nandu"))
    }
}
