package app.tandemforactual.ui.design.charts

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AreaChartAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun screenReaderCanAdjustTheSelectedPointAndHearItsValue() {
        val selected = mutableStateOf<Int?>(null)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AreaChart(
                    values = listOf(10L, 20L, 30L),
                    description = "Projected balance",
                    selected = selected.value,
                    accessibilityPointDescription = { "Point ${it + 1}, value ${(it + 1) * 10}" },
                    onScrub = { selected.value = it },
                )
            }
        }

        val chart = composeTestRule.onNodeWithContentDescription("Projected balance")
        chart.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            assertTrue(action?.invoke(1f) == true)
        }
        composeTestRule.waitForIdle()

        assertEquals(1, selected.value)
        val config = chart.fetchSemanticsNode().config
        assertEquals(
            ProgressBarRangeInfo(current = 1f, range = 0f..2f, steps = 1),
            config.getOrNull(SemanticsProperties.ProgressBarRangeInfo),
        )
        assertEquals("Point 2, value 20", config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun keyboardArrowsMoveBetweenChartPoints() {
        val selected = mutableStateOf<Int?>(null)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AreaChart(
                    values = listOf(10L, 20L, 30L),
                    description = "Projected balance",
                    selected = selected.value,
                    accessibilityPointDescription = { "Point ${it + 1}" },
                    onScrub = { selected.value = it },
                )
            }
        }

        val chart = composeTestRule.onNodeWithContentDescription("Projected balance")
        chart.performSemanticsAction(SemanticsActions.RequestFocus) { action ->
            assertTrue(action?.invoke() == true)
        }
        chart.performKeyInput {
            keyDown(Key.DirectionLeft)
            keyUp(Key.DirectionLeft)
        }

        assertEquals(1, selected.value)
        assertEquals("Point 2", chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun tappingTheLowPointKeepsItSelectedAndTheGuidesNameTheEdges() {
        val selected = mutableStateOf<Int?>(null)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AreaChart(
                    values = listOf(20L, 0L, 20L),
                    description = "Projected balance",
                    selected = selected.value,
                    accessibilityPointDescription = { "Point ${it + 1}" },
                    valueLabel = { "Value $it" },
                    edgeLabels = "Today" to "In 60 days",
                    onScrub = { selected.value = it },
                )
            }
        }

        val chart = composeTestRule.onNodeWithContentDescription("Projected balance")
        chart.performTouchInput { click(Offset(centerX, bottom - 22.dp.toPx())) }
        composeTestRule.waitForIdle()
        assertEquals(1, selected.value)

        chart.performTouchInput { click(Offset(width * 0.05f, top + 4f)) }
        composeTestRule.waitForIdle()
        assertNull(selected.value)

        chart.performCustomAccessibilityActionWithLabel("Show the lowest point")
        assertEquals(1, selected.value)
        composeTestRule.onNodeWithText("Today").assertExists()
        composeTestRule.onNodeWithText("In 60 days").assertExists()
    }
}
