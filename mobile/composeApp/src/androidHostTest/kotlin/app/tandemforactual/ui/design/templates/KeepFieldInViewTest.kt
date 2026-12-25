@file:OptIn(ExperimentalFoundationApi::class)

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.SHEET_CARD_BODY_TAG
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.design.rows.ProvideRowJumpScroll
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.scrollSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class KeepFieldInViewTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var above by mutableIntStateOf(500)
    private var message by mutableStateOf<String?>(null)

    @Test
    fun aPageWithoutAJumpScrollStaysWhereThePersonDraggedItOnceTheFollowEnded() {
        val scroll = TestScroll()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                val state = rememberScrollState().also { scroll.state = it }
                val requester = remember { BringIntoViewRequester() }
                var top by remember { mutableStateOf(0f) }
                KeepActiveFieldInView(0f, null to null, { top }, { 0 }, requester)
                Column(Modifier.fillMaxSize().testTag("page").verticalScroll(state)) {
                    Spacer(Modifier.height(900.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .bringIntoViewRequester(requester)
                            .onGloballyPositioned { top = it.positionInRoot().y },
                    )
                    Spacer(Modifier.height(1500.dp))
                }
            }
        }
        composeTestRule.mainClock.autoAdvance = false
        repeat(150) { composeTestRule.mainClock.advanceTimeByFrame() }
        val before = scroll.state.value
        composeTestRule.onNodeWithTag("page").performTouchInput { swipeUp(durationMillis = 120) }
        repeat(150) { composeTestRule.mainClock.advanceTimeByFrame() }
        val released = scroll.state.value
        repeat(90) { composeTestRule.mainClock.advanceTimeByFrame() }
        assertTrue(released > before)
        assertEquals(released, scroll.state.value)
    }

    @Test
    fun aSheetStaysWhereThePersonDraggedItOnceTheFollowEnded() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                ProvideNumberKeypad(null.numberSeparators()) {
                    TandemTaskSheet(visible = true, onDismissRequest = {}, onDismissed = {}) {
                        val requester = remember { BringIntoViewRequester() }
                        var top by remember { mutableStateOf(0f) }
                        KeepActiveFieldInView(0f, null to null, { top }, { 0 }, requester)
                        SheetCard {
                            Spacer(Modifier.height(500.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .bringIntoViewRequester(requester)
                                    .onGloballyPositioned { top = it.positionInRoot().y },
                            )
                            Spacer(Modifier.height(1500.dp))
                        }
                    }
                }
            }
        }
        composeTestRule.mainClock.autoAdvance = false
        repeat(150) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.onNodeWithTag(SHEET_CARD_BODY_TAG).performTouchInput { swipeUp(durationMillis = 120) }
        repeat(150) { composeTestRule.mainClock.advanceTimeByFrame() }
        val released = sheetScroll()
        repeat(90) { composeTestRule.mainClock.advanceTimeByFrame() }
        assertEquals(released, sheetScroll())
    }

    @Test
    fun aFieldLowOnAPageComesBackIntoViewWhenTheWindowGetsLower() {
        var windowHeight by mutableStateOf(640)
        val window =
            object : WindowInfo {
                override val isWindowFocused: Boolean get() = true
                override val containerSize: IntSize get() = IntSize(360, windowHeight)
            }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                    val requester = remember { BringIntoViewRequester() }
                    var top by remember { mutableStateOf(0f) }
                    KeepActiveFieldInView(0f, null to null, { top }, { 0 }, requester)
                    Column(Modifier.height(windowHeight.dp).clipToBounds().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(400.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("field")
                                .bringIntoViewRequester(requester)
                                .onGloballyPositioned { top = it.positionInRoot().y },
                        )
                        Spacer(Modifier.height(1500.dp))
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        windowHeight = 300
        composeTestRule.waitForIdle()
        assertFieldAbove(300.dp)
    }

    @Test
    fun aMessageThatGrowsTheFieldBlockIsBroughtIntoView() {
        var blockPx by mutableIntStateOf(48)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                val requester = remember { BringIntoViewRequester() }
                var top by remember { mutableStateOf(0f) }
                KeepActiveFieldInView(0f, null to null, { top }, { blockPx }, requester)
                Column(Modifier.height(300.dp).clipToBounds().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(240.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(blockPx.dp)
                            .testTag("field")
                            .bringIntoViewRequester(requester)
                            .onGloballyPositioned { top = it.positionInRoot().y },
                    )
                    Spacer(Modifier.height(1500.dp))
                }
            }
        }
        composeTestRule.waitForIdle()
        blockPx = 120
        composeTestRule.waitForIdle()
        assertFieldAbove(300.dp)
    }

    @Test
    fun aFieldLowOnAPageIsBroughtAboveAKeypadThatOpensUnderIt() {
        var keypadHeight by mutableIntStateOf(0)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                val requester = remember { BringIntoViewRequester() }
                var top by remember { mutableStateOf(0f) }
                var keypadTop by remember { mutableStateOf(0f) }
                KeepActiveFieldInView(keypadTop, null to null, { top }, { 48 }, requester)
                Column(Modifier.height(640.dp)) {
                    Column(Modifier.weight(1f).clipToBounds().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(400.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("field")
                                .bringIntoViewRequester(requester)
                                .onGloballyPositioned { top = it.positionInRoot().y },
                        )
                        Spacer(Modifier.height(1500.dp))
                    }
                    Box(Modifier.height(keypadHeight.dp).onGloballyPositioned { keypadTop = it.positionInRoot().y })
                }
            }
        }
        composeTestRule.waitForIdle()
        keypadHeight = 400
        composeTestRule.waitForIdle()
        assertFieldAbove(240.dp)
    }

    private val growingPage = ScrollState(0)

    private fun showGrowingPage() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                val requester = remember { BringIntoViewRequester() }
                var top by remember { mutableStateOf(0f) }
                ProvideRowJumpScroll(growingPage) { viewport ->
                    KeepActiveFieldInView(0f, null to message, { top }, { 48 }, requester)
                    Column(
                        Modifier
                            .height(300.dp)
                            .testTag("page")
                            .clipToBounds()
                            .then(viewport)
                            .verticalScroll(growingPage),
                    ) {
                        Spacer(Modifier.height(above.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("field")
                                .bringIntoViewRequester(requester)
                                .onGloballyPositioned { top = it.positionInRoot().y },
                        )
                        Spacer(Modifier.height(1500.dp))
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun pageScroll() =
        composeTestRule
            .onNodeWithTag("page")
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    @Test
    fun contentAboveTheFieldGrowingAfterTheRevealBringsTheFieldBackIntoView() {
        above = 500
        showGrowingPage()
        assertFieldAbove(300.dp)

        above = 600
        composeTestRule.waitForIdle()

        assertFieldAbove(300.dp)
    }

    @Test
    fun contentAboveTheFieldGrowingAfterThePersonScrolledAwayLeavesThePageWhereItIs() {
        above = 500
        showGrowingPage()
        composeTestRule.onNodeWithTag("page").performTouchInput { swipeDown(durationMillis = 120) }
        composeTestRule.waitForIdle()
        val scrolledAway = pageScroll()

        above = 600
        composeTestRule.waitForIdle()

        assertEquals(scrolledAway, pageScroll())
    }

    @Test
    fun aWheelOrKeyStepThatScrollsTheFieldAwayIsNotTakenBack() {
        above = 500
        showGrowingPage()
        assertFieldAbove(300.dp)

        composeTestRule.runOnIdle { growingPage.dispatchRawDelta(-200f) }
        composeTestRule.waitForIdle()
        val scrolledAway = pageScroll()
        above = 600
        composeTestRule.waitForIdle()

        assertEquals(scrolledAway, pageScroll())
    }

    @Test
    fun aMessageThatGoesAwayLeavesThePageWhereThePersonScrolledIt() {
        above = 500
        showGrowingPage()
        message = "That number is too large."
        assertFieldAbove(300.dp)

        composeTestRule.runOnIdle { growingPage.dispatchRawDelta(-200f) }
        composeTestRule.waitForIdle()
        val scrolledAway = pageScroll()
        message = null
        composeTestRule.waitForIdle()

        assertEquals(scrolledAway, pageScroll())
    }

    private fun assertFieldAbove(limit: Dp) {
        val field = composeTestRule.onNodeWithTag("field").getUnclippedBoundsInRoot()
        assertTrue(field.bottom <= limit, "the field $field should end above $limit, ${composeTestRule.scrollSummary()}")
    }

    private fun sheetScroll() =
        composeTestRule
            .onNodeWithTag(SHEET_CARD_BODY_TAG)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private class TestScroll {
        lateinit var state: ScrollState
    }
}
