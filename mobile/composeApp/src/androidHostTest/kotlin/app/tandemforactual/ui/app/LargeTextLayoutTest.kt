@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.ui.app.shell.hidesAddOverPageFoot
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** At the largest text and the narrowest windows the floating buttons and the sync ring leave the page its room. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LargeTextLayoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Composable
    private fun PageOverButton(shown: Boolean = true) {
        Box(Modifier.fillMaxSize()) {
            PageAboveFloatingActions(shown) { Box(Modifier.fillMaxSize().testTag(PAGE)) }
            FloatingTransactionAction(
                compact = false,
                enabled = true,
                onClick = {},
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = TandemSpacing.large, bottom = TandemSpacing.large)
                        .testTag(BUTTON),
            )
        }
    }

    private fun assertPageEndsAboveTheButton() {
        val page = composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot()
        val button = composeTestRule.onNodeWithTag(BUTTON).getBoundsInRoot()
        assertTrue(page.bottom <= button.top, "The page ends at ${page.bottom}, the button starts at ${button.top}")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun theAddButtonLiesBelowThePageAtTwiceTheTextSize() {
        show(2f) { PageOverButton() }
        assertPageEndsAboveTheButton()
    }

    @Test
    @Config(qualifiers = "w275dp-h640dp-xxhdpi")
    fun theAddButtonLiesBelowThePageInANarrowWindow() {
        show(1f) { PageOverButton() }
        assertPageEndsAboveTheButton()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun thePageKeepsItsFullHeightAtNormalSizes() {
        show(1f) { PageOverButton() }
        val page = composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot()
        val button = composeTestRule.onNodeWithTag(BUTTON).getBoundsInRoot()
        assertTrue(page.bottom > button.top)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun thePageKeepsItsRoomWhileItsButtonsAreHidden() {
        show(2f) { PageOverButton(shown = false) }
        val page = composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot()
        val root = composeTestRule.onRoot().getBoundsInRoot()
        assertEquals(root.bottom, page.bottom)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun theViewportKeepsItsHeightWhileScrollingToTheFootAndBack() {
        show(2f) {
            PageAboveFloatingActions(true) {
                LazyColumn(Modifier.fillMaxSize().testTag(PAGE)) { items(60) { Box(Modifier.fillMaxWidth().height(64.dp)) } }
            }
        }
        val before = composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot().bottom
        repeat(20) { composeTestRule.onNodeWithTag(PAGE).performTouchInput { swipeUp() } }
        composeTestRule.waitForIdle()
        assertEquals(before, composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot().bottom)
        repeat(20) { composeTestRule.onNodeWithTag(PAGE).performTouchInput { swipeDown() } }
        composeTestRule.waitForIdle()
        assertEquals(before, composeTestRule.onNodeWithTag(PAGE).getBoundsInRoot().bottom)
    }

    @Test
    @Config(qualifiers = "w280dp-h640dp-xxhdpi")
    fun countryPillsKeepEveryWordOnOneLineInANarrowWindow() {
        show(1f) {
            Box(Modifier.width(220.dp)) {
                PillGrid(
                    listOf("NL" to "Netherlands", "DE" to "Germany", "PT" to "Portugal", "CH" to "Switzerland"),
                    selected = "NL",
                    onSelect = {},
                    columns = 2,
                    flag = { it },
                )
            }
        }
        listOf("Netherlands", "Germany", "Portugal", "Switzerland").forEach { word ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeTestRule
                .onAllNodesWithText(word)
                .onFirst()
                .fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult]
                .action
                ?.invoke(layouts)
            assertEquals(1, layouts.single().lineCount, "$word breaks inside the word")
        }
    }

    @Test
    fun aDockedButtonNeverHidesOverTheAccountsFoot() {
        assertTrue(hidesAddOverPageFoot(AppRoute.ACCOUNTS, footUnderButton = true))
        assertFalse(hidesAddOverPageFoot(AppRoute.ACCOUNTS, footUnderButton = true, docked = true))
    }

    @Test
    fun theStripIsHeldOnlyWhileTheButtonsShowAndTheKeyboardIsClosed() {
        assertTrue(reservesActionStrip(tightWidth = true, buttonsShown = true, keyboardOpen = false))
        assertFalse(reservesActionStrip(tightWidth = true, buttonsShown = false, keyboardOpen = false))
        assertFalse(reservesActionStrip(tightWidth = true, buttonsShown = true, keyboardOpen = true))
        assertFalse(reservesActionStrip(tightWidth = false, buttonsShown = true, keyboardOpen = false))
    }

    @Test
    @Config(qualifiers = "w275dp-h640dp-xxhdpi")
    fun theSyncRingIsSmallerInANarrowWindow() {
        show(1f) {
            Box(Modifier.fillMaxWidth().height(400.dp)) {
                Box(Modifier.testTag(RING)) { SyncStatusRing(Lucide.CircleAlert, Color(0xFF7A4B00), active = false, caption = null) }
            }
        }
        val ring = composeTestRule.onNodeWithTag(RING).getUnclippedBoundsInRoot()
        assertTrue(ring.height <= 64.dp + TandemSpacing.medium * 2, "The ring's box is ${ring.height} tall")
    }

    private companion object {
        const val PAGE = "page"
        const val BUTTON = "button"
        const val RING = "ring"
    }
}
