package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrailingIconButtonsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        inRow: Boolean,
        onPrevious: () -> Unit = {},
        onNext: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(300.dp).padding(16.dp).testTag("row")) {
                    Row {
                        Spacer(Modifier.weight(1f))
                        TrailingIconButtons(Modifier.testTag("buttons"), inRow) {
                            TrailingIconButton(Lucide.ChevronLeft, "Previous day", onClick = onPrevious)
                            TrailingIconButton(Lucide.ChevronRight, "Next day", onClick = onNext)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun inARowTheGlyphsEndOnTheRowsEdgeWithoutMakingItTaller() {
        var clicks = 0
        show(inRow = true) { clicks += 1 }

        val row = composeTestRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val buttons = composeTestRule.onNodeWithTag("buttons").getUnclippedBoundsInRoot()
        val next = composeTestRule.onNodeWithContentDescription("Next day").getUnclippedBoundsInRoot()
        assertEquals(20.dp, buttons.bottom - buttons.top)
        assertEquals(68.dp, buttons.right - buttons.left)
        assertEquals(row.right, next.right - 14.dp)

        composeTestRule.onNodeWithContentDescription("Next day").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun adjacentTargetsHaveSeparateFullSizedHitAreas() {
        val taps = mutableListOf<String>()
        show(inRow = false, onPrevious = { taps += "previous" }, onNext = { taps += "next" })
        val previous = composeTestRule.onNodeWithContentDescription("Previous day")
        val next = composeTestRule.onNodeWithContentDescription("Next day")
        val previousBounds = previous.getUnclippedBoundsInRoot()
        val nextBounds = next.getUnclippedBoundsInRoot()
        assertEquals(48.dp, previousBounds.right - previousBounds.left)
        assertEquals(48.dp, previousBounds.bottom - previousBounds.top)
        assertEquals(48.dp, nextBounds.right - nextBounds.left)
        assertEquals(48.dp, nextBounds.bottom - nextBounds.top)
        assertEquals(previousBounds.right, nextBounds.left)
        val density = composeTestRule.density
        val previousEdge = with(density) { Offset((previousBounds.right - 1.dp).toPx(), (previousBounds.top + 2.dp).toPx()) }
        val nextEdge = with(density) { Offset((nextBounds.left + 1.dp).toPx(), (nextBounds.top + 2.dp).toPx()) }
        composeTestRule.onRoot().performTouchInput {
            click(previousEdge)
            click(nextEdge)
        }
        assertEquals(listOf("previous", "next"), taps)
    }

    @Test
    fun onALineOfTheirOwnTheyKeepTheirFullHeight() {
        show(inRow = false)

        val buttons = composeTestRule.onNodeWithTag("buttons").getUnclippedBoundsInRoot()
        assertEquals(48.dp, buttons.bottom - buttons.top)
    }
}
