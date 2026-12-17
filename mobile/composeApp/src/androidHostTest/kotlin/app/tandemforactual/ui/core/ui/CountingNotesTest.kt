package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.reports.NetWorthPoint
import app.tandemforactual.ui.feature.reports.ReportCountingNotes
import app.tandemforactual.ui.feature.reports.ReportDataBundle
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CountingNotesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState()

    private val flows =
        CountedFlows(
            CountingWindow("2026-12-01", "2026-12-15", soFar = true),
            emptyMap(),
            emptyMap(),
            0,
            UncategorizedOutflow(2, 1_500),
            mapOf("EUR" to -1_000L, "" to -5L),
            approximate = false,
        )

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    @Test
    fun uncategorizedPaymentsAndMissingRatesAreNoted() {
        show { CountingNotes(state, flows.uncategorizedOutflow, flows.unconverted) }

        composeTestRule.onNodeWithText("2 uncategorized payments", substring = true).assertExists()
        composeTestRule.onNodeWithText("EUR", substring = true).assertExists()
    }

    @Test
    fun nothingLeftOutShowsNoNote() {
        show { CountingNotes(state, UncategorizedOutflow(0, 0), emptyMap()) }

        composeTestRule.onAllNodesWithText("uncategorized", substring = true).assertCountEquals(0)
    }

    @Test
    fun spendingReportsNoteWhatTheyLeaveOutAndOthersDoNot() {
        val data = ReportDataBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, counted = flows)
        show {
            ReportCountingNotes(state, ReportKind.SPENDING_BY_CATEGORY, data)
            ReportCountingNotes(state, ReportKind.NET_WORTH, data)
            ReportCountingNotes(state, ReportKind.SPENDING_OVER_TIME, data.copy(counted = null))
        }

        composeTestRule.onAllNodesWithText("uncategorized", substring = true).assertCountEquals(1)
    }

    @Test
    fun netWorthNamesEachCurrencyLeftOutOfAnyMonth() {
        val months =
            listOf(
                NetWorthPoint("2026-11", "Nov", 0, 0, setOf("JPY")),
                NetWorthPoint("2026-12", "Dec", 0, 0, setOf("EUR", "JPY")),
            )
        val data = ReportDataBundle(emptyList(), emptyList(), emptyList(), emptyList(), months, null, counted = flows)
        show { ReportCountingNotes(state, ReportKind.NET_WORTH, data) }

        composeTestRule.onNodeWithText("Add a rate for EUR, JPY to include those accounts in the total.").assertExists()
        composeTestRule.onAllNodesWithText("uncategorized", substring = true).assertCountEquals(0)
    }
}
