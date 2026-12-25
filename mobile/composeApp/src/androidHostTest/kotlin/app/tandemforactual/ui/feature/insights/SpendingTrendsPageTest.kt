package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.TrendBaseline
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpendingTrendsPageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tappingAPillKeepsThePillsAndShowsNoFigureWhileTheNewReportLoads() {
        val names =
            RecordNames(
                emptyMap(),
                emptyMap(),
                emptyMap(),
                RecordNameFallbacks("None", "Deleted", "No payee", "Deleted", "No account", "Deleted"),
            )
        var baseline by mutableStateOf(TrendBaseline.LAST_MONTH)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SpendingTrendsPage(
                    AppState(),
                    LoadState.Loading,
                    names,
                    baseline,
                    "vs last month",
                    SpendingTrendsActions({
                        baseline = it
                    }, {}, { _, _ -> }),
                )
            }
        }
        composeTestRule.onNodeWithText("Last month").assertExists()
        composeTestRule.onNodeWithText("3-month average").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TrendBaseline.AVERAGE_3, baseline)
        composeTestRule.onNodeWithText("Last month").assertExists()
        composeTestRule.onNodeWithText("6-month average").assertExists()
        composeTestRule.onNodeWithText("vs last month", substring = true).assertDoesNotExist()
    }

    @Test
    fun aFailedReportShowsTheErrorBesideThePillsAndRetryAsksAgain() {
        val names =
            RecordNames(
                emptyMap(),
                emptyMap(),
                emptyMap(),
                RecordNameFallbacks("None", "Deleted", "No payee", "Deleted", "No account", "Deleted"),
            )
        var retried = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SpendingTrendsPage(
                    AppState(),
                    LoadState.Error(IllegalStateException("no figures")),
                    names,
                    TrendBaseline.LAST_MONTH,
                    "vs last month",
                    SpendingTrendsActions({}, { retried += 1 }, { _, _ -> }),
                )
            }
        }
        composeTestRule.onNodeWithText("Last month").assertExists()
        composeTestRule.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }
}
