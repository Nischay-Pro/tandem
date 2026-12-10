package app.tandemforactual.ui.core.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FloatingKeyboardTest {
    @Test
    fun aKeyboardAtTheFootOfTheScreenDocks() {
        assertFalse(keyboardFloats(false, 1_000.0, 1_366.0, 1_366.0, 1_366.0))
        assertFalse(keyboardFloats(true, 1_311.0, 1_366.0, 1_366.0, 1_366.0))
        assertFalse(keyboardFloats(true, 1_000.0, 1_365.6, 1_366.0, 1_366.0))
    }

    @Test
    fun aKeyboardStoppingShortOfTheFootFloats() {
        assertTrue(keyboardFloats(false, 700.0, 960.0, 1_366.0, 1_366.0))
        assertTrue(keyboardFloats(false, 80.0, 340.0, 1_366.0, 1_366.0))
    }

    @Test
    fun aKeyboardAtTheFootOfAWindowAboveTheScreensFootDocks() {
        assertFalse(keyboardFloats(true, 700.0, 1_100.0, 1_100.0, 1_366.0))
        assertTrue(keyboardFloats(false, 500.0, 760.0, 1_100.0, 1_366.0))
    }

    @Test
    fun aHiddenKeyboardKeepsItsLastState() {
        assertTrue(keyboardFloats(true, 1_366.0, 1_700.0, 1_366.0, 1_366.0))
        assertFalse(keyboardFloats(false, 1_366.0, 1_700.0, 1_366.0, 1_366.0))
        assertTrue(keyboardFloats(true, 0.0, 0.0, 1_366.0, 1_366.0))
    }
}
