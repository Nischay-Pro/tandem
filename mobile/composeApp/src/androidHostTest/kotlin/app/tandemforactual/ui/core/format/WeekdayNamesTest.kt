package app.tandemforactual.ui.core.format

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WeekdayNamesTest {
    private val original = Locale.getDefault()

    @AfterTest
    fun restore() = Locale.setDefault(original)

    @Test
    fun abbreviatedNamesAreThreeLettersMondayFirstInEnglish() {
        Locale.setDefault(Locale.US)

        assertEquals(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), (1..7).map(::abbreviatedWeekdayName))
    }
}
