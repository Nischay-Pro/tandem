package app.tandemforactual.ui.feature.schedules

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.app.WindowPresets
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = WindowPresets.PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduleRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val accounts = listOf(LiveAccountSummary("checking", "Checking", 120_000, AccountKind.BANK, offBudget = false))

    private val rent =
        LiveScheduleSummary("rent", "Rent", "2027-01-15", "\"2027-01-15\"", "checking", "Checking", null, -1_000, null, "is", true)

    private fun restoredState(snapshotBudgetId: String): AppState =
        AppState().apply {
            selectedBudgetId = "household-budget"
            val open =
                ScheduleSelectionState().apply {
                    selectedScheduleId = "rent"
                    showScheduleEditor = true
                }
            formSnapshots.put("schedule-sheet", snapshotBudgetId, open.snapshot("menu"))
        }

    private fun show(
        state: AppState,
        recordsRead: Boolean,
        schedules: State<List<LiveScheduleSummary>> = mutableStateOf(listOf(rent)),
    ) {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        if (recordsRead) session.recordsBudgetId = "household-budget"
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                UpcomingSchedulesScreen(state, session, schedules.value, accounts, emptyList())
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aRestoredSheetOpensOnceTheSchedulesArriveAfterTheFirstFrame() {
        val schedules = mutableStateOf(emptyList<LiveScheduleSummary>())
        show(restoredState("household-budget"), recordsRead = false, schedules)
        composeTestRule.onNodeWithText("Post now").assertDoesNotExist()

        schedules.value = listOf(rent)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Post now").assertExists()
    }

    @Test
    fun aRestoredScheduleSheetReopensWhileItsScheduleStillExists() {
        show(restoredState("household-budget"), recordsRead = false)

        composeTestRule.onNodeWithText("Post now").assertExists()
    }

    @Test
    fun aRestoredSheetOfAScheduleThatIsGoneClosesQuietly() {
        val state = restoredState("household-budget")
        show(state, recordsRead = true)

        composeTestRule.onNodeWithText("Post now").assertDoesNotExist()
        assertTrue(state.formSnapshots.isEmpty())
    }

    @Test
    fun aSheetOfAnotherBudgetIsNotOpened() {
        show(restoredState("holiday-budget"), recordsRead = false)

        composeTestRule.onNodeWithText("Post now").assertDoesNotExist()
    }
}
