package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import kotlin.time.toDuration
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RowJumpTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val jump = RowJump()
    private var languageTaps = 0
    private var shift by mutableIntStateOf(0)
    private lateinit var focusManager: FocusManager

    private fun showLongPage() {
        composeTestRule.setContent {
            focusManager = LocalFocusManager.current
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalRowJump provides jump) {
                    Box(Modifier.height(300.dp).offset { IntOffset(shift, 0) }) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            repeat(ROWS_ABOVE) { ListRow("Row $it", leading = RowLeading.None, onClick = {}) }
                            ListRow("Language", leading = RowLeading.Icon(Lucide.Languages), onClick = { languageTaps += 1 })
                            ToggleRow("Start on a weekday", "Move the start back", checked = false) {}
                        }
                    }
                }
            }
        }
    }

    private fun jumpAndSettle(
        title: String,
        at: TimeSource.Monotonic.ValueTimeMark = TimeSource.Monotonic.markNow(),
    ) {
        composeTestRule.mainClock.autoAdvance = false
        onUi { jump.jumpTo(title, at = at) }
        composeTestRule.mainClock.advanceTimeBy(JUMP_DONE_MILLIS)
    }

    private fun onUi(change: () -> Unit) {
        composeTestRule.runOnUiThread {
            change()
            Snapshot.sendApplyNotifications()
        }
    }

    @Test
    fun anInPlaceSettingScrollsIntoViewGlowsAndKeepsFocusUntilTheUserMovesIt() {
        showLongPage()
        composeTestRule.onNodeWithText("Start on a weekday").assertIsNotDisplayed()
        jumpAndSettle("Start on a weekday")

        composeTestRule.onNodeWithText("Start on a weekday").assertIsDisplayed().assertIsFocused()
        assertNull(jump.pending)
        assertEquals(0, languageTaps)
        onUi { focusManager.clearFocus() }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithText("Start on a weekday").assertIsNotFocused()
    }

    @Test
    fun aRowThatOpensASheetOpensItOnceItShows() {
        showLongPage()
        composeTestRule.runOnIdle { jump.jumpTo("Language", opens = true) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Language").assertIsDisplayed().assertIsNotFocused()
        composeTestRule.runOnIdle {
            assertEquals(1, languageTaps)
            assertNull(jump.pending)
        }
    }

    @Test
    fun aRowStillSlidingInWaitsUntilItSitsStill() {
        showLongPage()
        composeTestRule.mainClock.autoAdvance = false
        onUi {
            shift = OFF_SCREEN
            jump.jumpTo("Start on a weekday")
        }
        composeTestRule.mainClock.advanceTimeBy(SLIDING_MILLIS)
        composeTestRule.onNodeWithText("Start on a weekday").assertIsNotFocused()
        assertNotNull(jump.pending)

        onUi { shift = 0 }
        composeTestRule.mainClock.advanceTimeBy(JUMP_DONE_MILLIS)
        composeTestRule.onNodeWithText("Start on a weekday").assertIsDisplayed().assertIsFocused()
        assertNull(jump.pending)
    }

    @Test
    fun aRowThatNeverSettlesOrAStaleRequestIsLeftAlone() {
        showLongPage()
        onUi { shift = OFF_SCREEN }
        jumpAndSettle("Start on a weekday")
        composeTestRule.onNodeWithText("Start on a weekday").assertIsNotFocused()
        assertNull(jump.pending)
        onUi { shift = 0 }

        jumpAndSettle("Start on a weekday", TimeSource.Monotonic.markNow() - 10.toDuration(DurationUnit.SECONDS))
        composeTestRule.onNodeWithText("Start on a weekday").assertIsNotFocused()
        assertNull(jump.pending)
    }

    @Test
    fun onlyOneFreshClaimWinsAndAStaleRequestIsDropped() {
        jump.jumpTo("Theme")
        val fresh = assertNotNull(jump.pending)
        assertTrue(jump.claim(fresh))
        assertFalse(jump.claim(fresh))
        jump.jumpTo("Accent")
        jump.finish(fresh)
        assertEquals("Accent", jump.pending?.title)

        jump.jumpTo("Theme", at = TimeSource.Monotonic.markNow() - 10.toDuration(DurationUnit.SECONDS))
        val stale = assertNotNull(jump.pending)
        assertFalse(jump.claim(stale))
        assertNull(jump.pending)
        assertFalse(jump.claim(fresh))
    }

    private companion object {
        const val ROWS_ABOVE = 20
        const val OFF_SCREEN = 100_000
        const val SLIDING_MILLIS = 500L
        const val JUMP_DONE_MILLIS = 5_000L
    }
}
