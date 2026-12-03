package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class BottomNavigationLabelsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(width: Dp) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                Box(Modifier.width(width)) { BottomNavigation(selected = AppRoute.ACTIVITY, selectTab = {}) }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun labelsReadAtTwelveSpOrLarger() {
        show(411.dp)

        listOf("Home", "Accounts", "Activity", "Budget", "Reports").forEach { label ->
            val node = composeTestRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().single()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(layouts)
            val fontSize =
                layouts
                    .single()
                    .layoutInput.style.fontSize
            assertTrue(fontSize.value >= 12f, "$label is $fontSize")
        }
    }

    @Test
    fun aBarTooNarrowForItsLabelsShowsGlyphsThatStillNameTheirTab() {
        show(240.dp)

        listOf("Home", "Accounts", "Activity", "Budget", "Reports").forEach { label ->
            assertTrue(composeTestRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            composeTestRule.onNodeWithContentDescription(label).assertExists()
        }
    }
}
