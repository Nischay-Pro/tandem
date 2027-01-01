package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GoalTemplateProblemsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val problems =
        listOf("Rent", "Phone", "Water", "Groceries", "Holiday", "Car").map { "$it: Schedule $it bill does not exist" }

    /** At double text size in a window too short for the list, which scrolls as the sheet does. */
    private fun show(messages: List<String>) =
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Column(Modifier.height(240.dp).verticalScroll(rememberScrollState())) { GoalTemplateProblems(messages) }
                }
            }
        }

    private fun message(text: String) = composeTestRule.onNodeWithText(text, substring = true, useUnmergedTree = true)

    @Test
    fun everyProblemPastTheFourthIsBehindShowMore() {
        show(problems)
        message(problems[3]).assertExists()
        message(problems[4]).assertDoesNotExist()
        message("and 2 more").assertExists()

        composeTestRule
            .onNodeWithText("Show more")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(MIN_TOUCH_TARGET)
            .performClick()
        message(problems.joinToString("\n\n")).assertExists()
        message("and 2 more").assertDoesNotExist()

        composeTestRule
            .onNodeWithText("Show less")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        message(problems[4]).assertDoesNotExist()
        composeTestRule.onNodeWithText("Show more").assertExists()
    }

    @Test
    fun fourProblemsNeedNoToggle() {
        show(problems.take(4))
        message(problems[3]).assertExists()
        composeTestRule.onNodeWithText("Show more").assertDoesNotExist()
    }
}
