package app.tandemforactual.ui.feature.review

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewSwipeProgressTest {
    @Test
    fun aCardWithNoWidthYetShowsNoProgressInsteadOfNaN() {
        assertEquals(0f, swipeProgress(0f, 0f))
        assertEquals(0f, swipeProgress(40f, 0f))
        assertEquals(0f, swipeProgress(Float.NaN, 300f))
    }

    @Test
    fun progressGrowsWithTheDragAndStopsAtADecision() {
        assertEquals(0.5f, swipeProgress(48f, 300f), 0.001f)
        assertEquals(-1f, swipeProgress(-500f, 300f))
        assertEquals(1f, swipeProgress(96f, 300f), 0.001f)
    }
}
