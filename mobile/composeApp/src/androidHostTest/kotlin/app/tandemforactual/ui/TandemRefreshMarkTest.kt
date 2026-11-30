package app.tandemforactual.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.design.theme.TandemRefreshMark
import app.tandemforactual.ui.design.theme.refreshMarkStrokes
import kotlin.math.hypot
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemRefreshMarkTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun restsOnTheTandemMark() {
        val strokes = refreshMarkStrokes(0f)
        assertNear(Offset(4.615f, 9.359f), strokes[0].first())
        assertNear(Offset(27.179f, 6.912f), strokes[1].last())
        assertNear(Offset(15.897f, 28.536f), strokes[2].last())
    }

    @Test
    fun bendsIntoTwoSweepsAndAnArrowTip() {
        val strokes = refreshMarkStrokes(1f)
        for (stroke in listOf(strokes[0], strokes[2])) {
            for (point in listOf(stroke.first(), stroke.last())) {
                assertEquals(10.2f, hypot(point.x - 16f, point.y - 16f), 0.01f)
            }
        }
        assertNear(Offset(21.3f, 7f), strokes[1].first())
        assertNear(Offset(26.1f, 13.35f), strokes[1].last())
    }

    @Test
    fun describesTheRefreshState() {
        composeTestRule.setContent {
            TandemRefreshMark(morph = 1f, rotation = 90f, color = Color.Black, contentDescription = "Refreshing")
        }
        composeTestRule.onNodeWithContentDescription("Refreshing").assertExists()
    }

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }
}
