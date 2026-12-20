package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Dp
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

private const val ROW = "row"

@RunWith(RobolectricTestRunner::class)
class SwipeToDeleteTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aFlickDeletesOnlyOnceTheRowHasMovedAFifthOfItsWidth() {
        assertFalse(swipeDeletes(offset = -30f, velocity = -5_000f, width = 1_000))
        assertTrue(swipeDeletes(offset = -250f, velocity = -5_000f, width = 1_000))
        assertFalse(swipeDeletes(offset = -250f, velocity = -100f, width = 1_000))
        assertTrue(swipeDeletes(offset = -450f, velocity = 0f, width = 1_000))
        assertFalse(swipeDeletes(offset = -450f, velocity = -5_000f, width = 0))
    }

    @Test
    fun aRowHeldForAnAnswerStaysAwayThenSlidesBackAsSoonAsItIsLetGo() {
        var held by mutableStateOf(false)
        var deleted = 0
        setRow(held = { held }) {
            deleted++
            held = true
        }

        composeTestRule.onNodeWithTag(ROW).performTouchInput { swipeLeft() }
        composeTestRule.mainClock.advanceTimeBy(10_000)
        composeTestRule.waitForIdle()

        assertEquals(1, deleted)
        assertTrue(rowLeft() < 0.dp)

        held = false
        composeTestRule.waitForIdle()

        assertEquals(0.dp, rowLeft())
    }

    @Test
    fun aRowNobodyAsksAboutComesBackOnItsOwn() {
        var deleted = 0
        setRow(held = { false }) { deleted++ }

        composeTestRule.onNodeWithTag(ROW).performTouchInput { swipeLeft() }
        composeTestRule.mainClock.advanceTimeBy(10_000)
        composeTestRule.waitForIdle()

        assertEquals(1, deleted)
        assertEquals(0.dp, rowLeft())
    }

    @Test
    fun deleteActionUsesTheSameConfirmationCallbackAndIsUnavailableWhileHeld() {
        var held by mutableStateOf(false)
        var deleted = 0
        setRow(held = { held }) {
            deleted++
            held = true
        }
        val row = composeTestRule.onNodeWithTag(ROW)
        val action =
            row
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.CustomActions)
                .orEmpty()
                .single()
        composeTestRule.runOnIdle { assertTrue(action.action()) }
        assertEquals(1, deleted)
        assertTrue(
            row
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.CustomActions)
                .orEmpty()
                .isEmpty(),
        )
        composeTestRule.runOnIdle { held = false }
        assertEquals(0.dp, rowLeft())
        val restored =
            row
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.CustomActions)
                .orEmpty()
                .single()
        assertEquals(action.label, restored.label)
    }

    private fun setRow(
        held: () -> Boolean,
        onDelete: () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SwipeToDeleteBox(onDelete, Modifier.width(300.dp), held = held()) { actions ->
                    Box(actions.fillMaxWidth().height(56.dp).testTag(ROW))
                }
            }
        }
    }

    private fun rowLeft(): Dp = composeTestRule.onNodeWithTag(ROW).getUnclippedBoundsInRoot().left
}
