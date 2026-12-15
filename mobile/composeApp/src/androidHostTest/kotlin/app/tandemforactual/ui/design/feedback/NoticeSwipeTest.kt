package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoticeSwipeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var dismissed = 0

    private fun showNotice(
        reduceMotion: Boolean,
        enabled: Boolean = true,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                Box(Modifier.fillMaxWidth().padding(16.dp).swipeToDismissNotice(enabled) { dismissed++ }) {
                    Text("Transaction deleted", Modifier.fillMaxWidth())
                }
            }
        }
    }

    @Test
    fun farOrFastSidewaysSwipesClearTheNotice() {
        assertTrue(noticeSwipeDismisses(offset = 400f, velocity = 0f, width = 1000))
        assertTrue(noticeSwipeDismisses(offset = -400f, velocity = 0f, width = 1000))
        assertTrue(noticeSwipeDismisses(offset = 150f, velocity = 3_000f, width = 1000))
        assertTrue(noticeSwipeDismisses(offset = -150f, velocity = -3_000f, width = 1000))
        assertFalse(noticeSwipeDismisses(offset = 200f, velocity = 0f, width = 1000))
        assertFalse(noticeSwipeDismisses(offset = 50f, velocity = 3_000f, width = 1000))
        assertFalse(noticeSwipeDismisses(offset = 400f, velocity = -3_000f, width = 1000))
        assertFalse(noticeSwipeDismisses(offset = 0f, velocity = 3_000f, width = 1000))
        assertFalse(noticeSwipeDismisses(offset = 400f, velocity = 0f, width = 0))
    }

    @Test
    fun swipingRightClearsIt() {
        showNotice(reduceMotion = false)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun swipingLeftClearsIt() {
        showNotice(reduceMotion = true)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun aSlowSwipePastTheThresholdClearsItWithoutAFling() {
        showNotice(reduceMotion = true)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput {
            swipeRight(left + width * 0.05f, left + width * 0.6f, durationMillis = 2_000)
        }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun aShortSlowSwipeSpringsBack() {
        showNotice(reduceMotion = true)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput {
            swipeRight(centerX, centerX + 30f, durationMillis = 1_000)
        }
        composeTestRule.waitForIdle()

        assertEquals(0, dismissed)
    }

    @Test
    fun aNoticeBehindTheFrontOneIgnoresSwipes() {
        showNotice(reduceMotion = true, enabled = false)

        composeTestRule.onNodeWithText("Transaction deleted").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()

        assertEquals(0, dismissed)
    }
}
