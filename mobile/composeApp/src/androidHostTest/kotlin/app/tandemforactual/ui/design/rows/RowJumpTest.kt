@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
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
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RowJumpTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val jump = RowJump()
    private var languageTaps = 0
    private var shift by mutableIntStateOf(0)
    private var weekday by mutableStateOf(false)
    private var lockedSync by mutableStateOf(false)
    private var showLater by mutableStateOf(false)
    private var noteTaps = 0
    private val note = TextFieldState()
    private lateinit var focusManager: FocusManager
    private lateinit var inputModes: InputModeManager
    private var probeTaps = 0
    private var probeControlFocused = false
    private lateinit var scroll: ScrollState

    private fun showLongPage(
        snapScroll: Boolean = false,
        attachViewport: Boolean = true,
        touch: Boolean = false,
    ) {
        composeTestRule.setContent {
            focusManager = LocalFocusManager.current
            inputModes = LocalInputModeManager.current
            scroll = rememberScrollState()
            CompositionLocalProvider(LocalInputModeManager provides if (touch) TouchInput else inputModes) {
                TandemPage(snapScroll, attachViewport)
            }
        }
    }

    @Composable
    private fun TandemPage(
        snapScroll: Boolean,
        attachViewport: Boolean,
    ) {
        TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            ProvideRowJump(jump) {
                Box(Modifier.height(300.dp).offset { IntOffset(shift, 0) }) {
                    if (snapScroll) {
                        ProvideRowJumpScroll(scroll) { viewport ->
                            Box(if (attachViewport) viewport else Modifier) { LongPage() }
                        }
                    } else {
                        LongPage()
                    }
                }
            }
        }
    }

    @Composable
    private fun LongPage() {
        Column(Modifier.verticalScroll(scroll)) {
            ToggleRow("Sync while locked", "Sync in the background", checked = lockedSync) { lockedSync = it }
            repeat(ROWS_ABOVE) { ListRow("Row $it", leading = RowLeading.None, onClick = {}) }
            ListRow("Language", leading = RowLeading.Icon(Lucide.Languages), onClick = { languageTaps += 1 })
            ToggleRow("Start on a weekday", "Move the start back", checked = weekday) { weekday = it }
            ListRow("Note", leading = RowLeading.None, onClick = { noteTaps += 1 }, trailingContent = {
                BasicTextField(note, Modifier.width(120.dp).testTag("note-field"))
            })
            if (showLater) ToggleRow("Later row", checked = false) {}
            Box(
                Modifier
                    .rowJumpTarget("Probe") { probeTaps += 1 }
                    .onFocusChanged { probeControlFocused = it.isFocused }
                    .clickable { probeTaps += 1 },
            ) { Text("Probe") }
        }
    }

    private fun jumpAndSettle(
        title: String,
        fallback: String? = null,
    ) {
        composeTestRule.mainClock.autoAdvance = false
        onUi { jump.jumpTo(title, fallback = fallback) }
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

        jumpAndSettle("Later row")
        assertNull(jump.pending)
        onUi { showLater = true }
        composeTestRule.mainClock.advanceTimeBy(JUMP_DONE_MILLIS)
        composeTestRule.onNodeWithText("Later row").assertIsNotFocused()
    }

    @Test
    fun keysTypedInAFieldInsideTheRowStayInTheField() {
        showLongPage()
        jumpAndSettle("Note")
        composeTestRule.onNodeWithText("Note").assertIsFocused()
        composeTestRule.onNodeWithTag("note-field", useUnmergedTree = true).performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("note-field", useUnmergedTree = true).assertIsFocused().performKeyInput {
            pressKey(Key.Spacebar)
            pressKey(Key.Enter)
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(0, noteTaps)
    }

    @Test
    fun inTouchModeTheFocusStaysOnTheRowAndOffItsControl() {
        showLongPage(touch = true)
        jumpAndSettle("Probe")
        composeTestRule.onNodeWithText("Probe").assertIsDisplayed().assertIsFocused()
        assertFalse(probeControlFocused)
        assertEquals(0, probeTaps)
    }

    @Test
    fun withAKeyboardTheRowsOwnControlTakesFocusAndEnterRunsIt() {
        showLongPage()
        onUi { inputModes.requestInputMode(InputMode.Keyboard) }
        jumpAndSettle("Probe")
        assertTrue(probeControlFocused)
        composeTestRule.onNodeWithText("Probe").performKeyInput { pressKey(Key.Enter) }
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(1, probeTaps)

        onUi { inputModes.requestInputMode(InputMode.Keyboard) }
        jumpAndSettle("Start on a weekday")
        composeTestRule.onNodeWithText("Start on a weekday").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithText("Start on a weekday").assertIsOn()

        onUi { inputModes.requestInputMode(InputMode.Keyboard) }
        jumpAndSettle("Language")
        composeTestRule.onNodeWithText("Language").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(1, languageTaps)
    }

    @Test
    fun withMotionReducedThePageSnapsToTheRowInsteadOfScrolling() {
        showLongPage(snapScroll = true)
        composeTestRule.mainClock.autoAdvance = false
        onUi { jump.jumpTo("Start on a weekday") }
        var frames = 0
        while (scroll.value == 0 && frames < MAX_FRAMES) {
            composeTestRule.mainClock.advanceTimeByFrame()
            frames += 1
        }
        val snapped = scroll.value
        assertTrue(snapped > 0)
        composeTestRule.mainClock.advanceTimeBy(JUMP_DONE_MILLIS)
        assertEquals(snapped, scroll.value)
        composeTestRule.onNodeWithText("Start on a weekday").assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun aPageThatNeverPlacesItsViewportStillScrollsToTheRow() {
        showLongPage(snapScroll = true, attachViewport = false)
        jumpAndSettle("Start on a weekday")
        composeTestRule.onNodeWithText("Start on a weekday").assertIsDisplayed().assertIsFocused()
        assertTrue(scroll.value > 0)
        assertNull(jump.pending)
    }

    @Test
    fun aRowHiddenBehindAnOffSwitchJumpsToTheSwitchInstead() {
        showLongPage()
        onUi { scroll.dispatchRawDelta(LOTS) }
        jumpAndSettle("Widget amounts", fallback = "Sync while locked")
        composeTestRule.onNodeWithText("Sync while locked").assertIsDisplayed().assertIsFocused()
        assertNull(jump.pending)

        jumpAndSettle("Start on a weekday", fallback = "Sync while locked")
        composeTestRule.onNodeWithText("Start on a weekday").assertIsDisplayed().assertIsFocused()
        composeTestRule.onNodeWithText("Sync while locked").assertIsNotFocused()
    }

    @Test
    fun onlyOneClaimWinsAndAnUnclaimedRequestExpires() {
        jump.jumpTo("Theme")
        val fresh = assertNotNull(jump.pending)
        assertTrue(jump.claim(fresh))
        assertFalse(jump.claim(fresh))
        jump.jumpTo("Accent")
        jump.finish(fresh)
        assertEquals("Accent", jump.pending?.title)

        val accent = assertNotNull(jump.pending)
        jump.expire(accent)
        assertNull(jump.pending)
        assertFalse(jump.claim(accent))

        jump.jumpTo("Theme")
        val claimed = assertNotNull(jump.pending)
        assertTrue(jump.claim(claimed))
        jump.expire(claimed)
        assertEquals(claimed, jump.pending)
        assertFalse(jump.claim(fresh))
    }

    private object TouchInput : InputModeManager {
        override val inputMode = InputMode.Touch

        override fun requestInputMode(inputMode: InputMode) = inputMode == InputMode.Touch
    }

    private companion object {
        const val ROWS_ABOVE = 20
        const val OFF_SCREEN = 100_000
        const val SLIDING_MILLIS = 500L
        const val JUMP_DONE_MILLIS = 5_000L
        const val MAX_FRAMES = 60
        const val LOTS = 100_000f
    }
}
