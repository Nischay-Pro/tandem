package app.tandemforactual.ui.app

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PaneDividerDirectionTest {
    @Test
    fun dragsFollowTheFingerInBothDirections() {
        assertEquals(50f, paneDragDeltaDp(100f, 2f, rtl = false))
        assertEquals(-50f, paneDragDeltaDp(100f, 2f, rtl = true))
        assertEquals(50f, paneDragDeltaDp(-100f, 2f, rtl = true))
    }

    @Test
    fun arrowKeysPointTheWayTheDividerMovesUnderRightToLeft() {
        assertEquals(24f, paneKeyStepDp(Key.DirectionRight, rtl = false))
        assertEquals(-24f, paneKeyStepDp(Key.DirectionLeft, rtl = false))
        assertEquals(-24f, paneKeyStepDp(Key.DirectionRight, rtl = true))
        assertEquals(24f, paneKeyStepDp(Key.DirectionLeft, rtl = true))
        assertNull(paneKeyStepDp(Key.Enter, rtl = true))
    }
}
