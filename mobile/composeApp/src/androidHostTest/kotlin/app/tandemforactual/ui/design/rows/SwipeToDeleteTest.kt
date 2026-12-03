package app.tandemforactual.ui.design.rows

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipeToDeleteTest {
    @Test
    fun aFlickDeletesOnlyOnceTheRowHasMovedAFifthOfItsWidth() {
        assertFalse(swipeDeletes(offset = -30f, velocity = -5_000f, width = 1_000))
        assertTrue(swipeDeletes(offset = -250f, velocity = -5_000f, width = 1_000))
        assertFalse(swipeDeletes(offset = -250f, velocity = -100f, width = 1_000))
        assertTrue(swipeDeletes(offset = -450f, velocity = 0f, width = 1_000))
        assertFalse(swipeDeletes(offset = -450f, velocity = -5_000f, width = 0))
    }
}
