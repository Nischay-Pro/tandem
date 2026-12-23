package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.store.ExperimentalCardFeature
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w800dp-h1200dp")
class ExperimentalCardNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun eachHiddenCardNamesTheExperimentalFeatureToTurnOnInActual() {
        var feature by mutableStateOf(ExperimentalCardFeature.BUDGET_ANALYSIS)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { ExperimentalCardNotice("Retirement", feature) }
        }
        composeTestRule.onNodeWithText("Retirement").assertExists()
        val settings =
            mapOf(
                ExperimentalCardFeature.BUDGET_ANALYSIS to "Budget Analysis Report",
                ExperimentalCardFeature.BALANCE_FORECAST to "Balance Forecast Report",
                ExperimentalCardFeature.FORMULA to "Excel formula mode",
                ExperimentalCardFeature.SANKEY to "Sankey report",
                ExperimentalCardFeature.MONTE_CARLO to "Monte Carlo Analysis Report",
            )
        settings.forEach { (shown, name) ->
            composeTestRule.runOnIdle { feature = shown }
            composeTestRule
                .onNodeWithText(
                    "Actual shows this card only while its experimental feature “$name” is on. Turn it on in Actual’s settings, " +
                        "under Experimental features, to see the card here.",
                ).assertExists()
        }
    }
}
