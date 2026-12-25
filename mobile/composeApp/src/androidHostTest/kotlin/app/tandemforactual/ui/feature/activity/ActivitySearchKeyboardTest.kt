package app.tandemforactual.ui.feature.activity

import kotlin.test.Test
import kotlin.test.assertEquals

class ActivitySearchKeyboardTest {
    @Test
    fun theFirstRowIsTheItemAfterEverythingAboveTheRows() {
        assertEquals(2, firstResultItemIndex(itemCount = 5, rows = 3))
        assertEquals(0, firstResultItemIndex(itemCount = 3, rows = 3))
        assertEquals(0, firstResultItemIndex(itemCount = 1, rows = 4))
    }
}
