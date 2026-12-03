package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackProgressTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(active: () -> Boolean): BackProgress {
        lateinit var back: BackProgress
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                back = rememberBackProgress(active())
            }
        }
        composeTestRule.waitForIdle()
        return back
    }

    @Test
    fun aCancelledGestureSpringsBackToRest() {
        val back = show { true }

        composeTestRule.runOnIdle { back.update(0.6f, -1f) }
        assertEquals(0.6f, back.progress)
        assertEquals(-1f, back.direction)

        composeTestRule.runOnIdle { back.update(0f, 1f) }
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()

        assertEquals(0f, back.progress)
    }

    @Test
    fun anOverlayThatStaysOpenAfterBackSpringsBack() {
        val back = show { true }

        composeTestRule.runOnIdle {
            back.update(0.8f, 1f)
            back.update(1f, 1f)
        }
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()

        assertEquals(0f, back.progress)
    }

    @Test
    fun aClosedOverlayKeepsItsPreviewUntilItOpensAgain() {
        var open by mutableStateOf(true)
        val back = show { open }

        composeTestRule.runOnIdle {
            back.update(1f, 1f)
            open = false
        }
        composeTestRule.waitForIdle()
        assertEquals(1f, back.progress)

        open = true
        composeTestRule.waitForIdle()

        assertEquals(0f, back.progress)
    }
}
