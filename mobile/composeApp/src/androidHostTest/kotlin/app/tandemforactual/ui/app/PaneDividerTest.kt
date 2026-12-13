package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.width
import app.tandemforactual.ui.core.PANE_DIVIDER_TAG
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1000dp-h700dp")
class PaneDividerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theListStaysUsableAndTheDetailKeepsItsMinimum() {
        assertEquals(280f..660f, listPaneWidthRange(1_000f))
        assertEquals(280f, resizedListPaneWidth(0.1f, 1_000f))
        assertEquals(660f, resizedListPaneWidth(0.9f, 1_000f))
        assertEquals(500f, resizedListPaneWidth(0.5f, 1_000f))
        assertEquals(listPaneWidth(1_000f).value, resizedListPaneWidth(null, 1_000f))
        assertEquals(listPaneWidth(1_000f).value, resizedListPaneWidth(Float.NaN, 1_000f))
        assertEquals(0.66f, listPaneFraction(900f, 1_000f))
        assertEquals(280f..280f, listPaneWidthRange(500f))
    }

    @Test
    fun theChosenWidthIsKeptOnThisDevice() {
        val state = AppState().apply { listPaneFraction = 0.45f }
        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        assertEquals(0.45f, restored.listPaneFraction)

        val unset = AppState().apply { restorePersistentSettings(AppState().persistentSettings()) }
        assertNull(unset.listPaneFraction)
        val bad = AppState().apply { restorePersistentSettings(mapOf("listPaneFraction" to "4")) }
        assertNull(bad.listPaneFraction)
    }

    @Test
    fun draggingTheDividerWidensTheListAndSavesTheShare() {
        val saved = mutableStateOf<Float?>(null)
        setPanes(saved)
        val before = composeTestRule.onNodeWithText("List").getUnclippedBoundsInRoot().width

        composeTestRule.onNodeWithTag(PANE_DIVIDER_TAG).performTouchInput { swipeRight(centerX, centerX + 300f) }
        composeTestRule.waitForIdle()

        val fraction = assertNotNull(saved.value)
        assertTrue(fraction > resizedListPaneWidth(null, 1_000f) / 1_000f)
        assertTrue(composeTestRule.onNodeWithText("List").getUnclippedBoundsInRoot().width > before)
    }

    @Test
    fun screenReadersAdjustTheSplitWithinItsRange() {
        val saved = mutableStateOf<Float?>(0.4f)
        setPanes(saved)
        val divider = composeTestRule.onNodeWithTag(PANE_DIVIDER_TAG)
        val width =
            composeTestRule
                .onRoot()
                .getUnclippedBoundsInRoot()
                .width.value
        val range = divider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0.4f * width, range.current, 0.5f)
        assertEquals(listPaneWidthRange(width), range.range)

        divider.performSemanticsAction(SemanticsActions.SetProgress) { it(5_000f) }
        composeTestRule.waitForIdle()

        assertEquals(listPaneFraction(5_000f, width), saved.value)
    }

    private fun setPanes(saved: androidx.compose.runtime.MutableState<Float?>) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalListPaneFraction provides saved) {
                    Box(Modifier.fillMaxSize()) {
                        ListDetailPanes(
                            detailKey = "a",
                            emptyTitle = "Empty",
                            emptyMessage = "Nothing open",
                            list = { Text("List", Modifier.fillMaxSize()) },
                            detail = { Text("Detail") },
                        )
                    }
                }
            }
        }
    }
}
