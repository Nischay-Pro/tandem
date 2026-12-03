package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.math.abs
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class BottomBarSpaceTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var space: BottomBarSpace

    private fun page(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                space = remember { BottomBarSpace(mutableFloatStateOf(BAR_PX)) }
                Box(Modifier.fillMaxSize().testTag("page").bottomBarPage(space)) {
                    CompositionLocalProvider(LocalBottomBarSpace provides space) { content() }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aListThatReachesThePagesFootRunsUnderTheBarAndStillShowsItsLastRow() {
        page {
            PageLazyColumn(modifier = Modifier.testTag("list")) {
                items((1..40).map { "Row $it" }) { Text(it, Modifier.height(48.dp)) }
            }
        }

        assertTrue(space.passedUnder)
        val pageBottom = bottomOf("page")
        assertTrue(abs(bottomOf("list") - pageBottom) < 1f, "the list should reach the page's foot")
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(39)
        val lastRow = composeTestRule.onNodeWithText("Row 40").fetchSemanticsNode().boundsInRoot
        assertTrue(lastRow.bottom <= pageBottom - BAR_PX + 1f, "the last row should scroll clear of the bar")
    }

    @Test
    fun aPageEndingInControlsStaysAboveTheBar() {
        page {
            Column(Modifier.fillMaxSize()) {
                PageLazyColumn(modifier = Modifier.weight(1f).testTag("list")) {
                    items((1..40).map { "Row $it" }) { Text(it, Modifier.height(48.dp)) }
                }
                Text("Save", Modifier.fillMaxWidth().height(48.dp).testTag("save"))
            }
        }

        assertFalse(space.passedUnder)
        assertTrue(bottomOf("save") <= bottomOf("page") - BAR_PX + 1f, "controls under a list should stay above the bar")
    }

    @Test
    fun aPageWithoutAListStaysAboveTheBar() {
        page {
            Box(Modifier.fillMaxSize().testTag("content"))
        }

        assertFalse(space.passedUnder)
        assertTrue(abs(bottomOf("content") - (bottomOf("page") - BAR_PX)) < 1f)
    }

    private fun bottomOf(tag: String): Float =
        composeTestRule
            .onNodeWithTag(tag)
            .fetchSemanticsNode()
            .boundsInRoot.bottom

    private companion object {
        const val BAR_PX = 120f
    }
}
