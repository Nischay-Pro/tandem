package app.tandemforactual.ui.design.inputs

import app.tandemforactual.ui.design.theme.TandemMotion
import kotlin.test.Test
import kotlin.test.assertEquals

class TandemPressableTest {
    @Test
    fun aPressSinksTheElementUnlessMotionIsReduced() {
        assertEquals(TandemMotion.PRESSED_SCALE, pressedScale(pressed = true, reduceMotion = false))
        assertEquals(1f, pressedScale(pressed = true, reduceMotion = true))
        assertEquals(1f, pressedScale(pressed = false, reduceMotion = false))
    }
}
