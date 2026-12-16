package app.tandemforactual.ui.design.inputs

import kotlin.test.Test
import kotlin.test.assertEquals

class PillScrollTargetTest {
    @Test
    fun aPillAlreadyInViewKeepsTheRowWhereItIs() {
        assertEquals(0, pillScrollTarget(200 until 300, scrolled = 0, viewport = 400, marginPx = 16))
    }

    @Test
    fun aPillPastEitherEdgeScrollsOnlyFarEnoughToShowIt() {
        assertEquals(216, pillScrollTarget(500 until 600, scrolled = 0, viewport = 400, marginPx = 16))
        assertEquals(84, pillScrollTarget(100 until 200, scrolled = 150, viewport = 400, marginPx = 16))
    }

    @Test
    fun anUnmeasuredRowStaysPut() {
        assertEquals(30, pillScrollTarget(500 until 600, scrolled = 30, viewport = 0, marginPx = 16))
    }
}
