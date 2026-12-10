package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import app.tandemforactual.data.flow.AgeOfMoney
import app.tandemforactual.data.flow.AgeOfMoneyPoint
import app.tandemforactual.ui.app.windowFitProblems
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h800dp")
class AgeOfMoneyCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val help =
        "How long money sits before you spend it. Tandem spends your oldest income first and averages the age of the money " +
            "behind your last 10 payments."

    private val age =
        AgeOfMoney(
            36,
            listOf(AgeOfMoneyPoint("2026-01", 10), AgeOfMoneyPoint("2026-02", 25), AgeOfMoneyPoint("2026-03", 36)),
        )

    private fun show(
        load: LoadState<AgeOfMoney>,
        onRetry: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AgeOfMoneyCardView(load, onRetry)
                    }
                }
            }
        }
    }

    @Test
    fun showsTodaysValueAndTheMonthEndTrend() {
        show(LoadState.Ready(age))

        composeTestRule.onNodeWithText("36 days").assertExists()
        composeTestRule.onNodeWithText("Today").assertExists()
        composeTestRule
            .onNodeWithContentDescription("Age of Money at the end of each month")
            .performSemanticsAction(SemanticsActions.SetProgress) { action -> assertTrue(action(0f)) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("10 days").assertExists()
        assertEquals(emptyList(), composeTestRule.windowFitProblems("Age of Money"))
    }

    @Test
    fun tappingTheTitleExplainsTheMetric() {
        show(LoadState.Ready(age))
        composeTestRule.onNodeWithText(help).assertDoesNotExist()

        composeTestRule.onNodeWithText("Age of Money").assertHasClickAction().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(help).assertExists()
        assertEquals(emptyList(), composeTestRule.windowFitProblems("Age of Money explained"))
    }

    @Test
    fun notEnoughHistorySaysSoInsteadOfANumber() {
        show(LoadState.Empty)

        composeTestRule.onNodeWithText("Not enough history yet").assertExists()
        composeTestRule
            .onNodeWithText("Age of Money shows once the income you’ve recorded covers your recent spending.")
            .assertExists()
        composeTestRule.onNodeWithText("days", substring = true).assertDoesNotExist()
        assertEquals(emptyList(), composeTestRule.windowFitProblems("Age of Money without history"))
    }

    @Test
    fun aFailedLoadCanBeTriedAgain() {
        var retries = 0
        show(LoadState.Error(IllegalStateException("offline"))) { retries += 1 }

        composeTestRule.onNodeWithText("Try again").performClick()

        assertEquals(1, retries)
    }
}
