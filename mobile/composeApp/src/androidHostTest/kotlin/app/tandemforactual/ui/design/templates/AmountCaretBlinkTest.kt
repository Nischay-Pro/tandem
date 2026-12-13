package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.CARET_BLINKS
import app.tandemforactual.ui.core.CARET_BLINK_MILLIS
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AmountCaretBlinkTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var caret: State<Boolean>
    private var amount by mutableStateOf("1")

    private fun show(blinking: Boolean) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { caret = rememberCaretShown(blinking, amount) }
        composeTestRule.mainClock.advanceTimeByFrame()
    }

    private fun advance(millis: Long) {
        composeTestRule.mainClock.advanceTimeBy(millis)
        composeTestRule.waitForIdle()
    }

    @Test
    fun blinksInStepsThenRestsShown() {
        show(blinking = true)
        advance(HALF_BLINK)
        assertTrue(caret.value)
        advance(CARET_BLINK_MILLIS)
        assertFalse(caret.value)
        advance(CARET_BLINK_MILLIS)
        assertTrue(caret.value)
        advance(CARET_BLINK_MILLIS * CARET_BLINKS)
        assertTrue(caret.value)
        advance(CARET_BLINK_MILLIS)
        assertTrue(caret.value)
    }

    @Test
    fun typingRestartsTheBlink() {
        show(blinking = true)
        advance(CARET_BLINK_MILLIS * (CARET_BLINKS + 2))
        amount = "12"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeByFrame()
        advance(HALF_BLINK)
        assertTrue(caret.value)
        advance(CARET_BLINK_MILLIS)
        assertFalse(caret.value)
    }

    @Test
    fun staysShownWhenNotBlinking() {
        show(blinking = false)
        advance(CARET_BLINK_MILLIS + HALF_BLINK)
        assertTrue(caret.value)
    }
}

private const val HALF_BLINK = CARET_BLINK_MILLIS / 2
