package app.tandemforactual.ui.feature.schedules

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = WindowPresets.PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduleOpenRequestTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val accounts = listOf(LiveAccountSummary("checking", "Checking", 120_000, AccountKind.BANK, offBudget = false))

    private val rent =
        LiveScheduleSummary("rent", "Rent", "2000-01-15", "\"2000-01-15\"", "checking", "Checking", null, -1_000, null, "is", true)

    private fun show(
        state: AppState,
        schedules: State<List<LiveScheduleSummary>> = mutableStateOf(listOf(rent)),
    ) {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                UpcomingSchedulesScreen(state, session, schedules.value, accounts, emptyList())
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun editRequest() =
        AppState().apply {
            pendingScheduleToOpenId = "rent"
            pendingScheduleEditId = "rent"
        }

    @Test
    fun aScheduleOpenedFromAnotherScreenShowsItsActions() {
        val state = AppState().apply { pendingScheduleToOpenId = "rent" }
        show(state)

        composeTestRule.onNodeWithText("Post now").assertExists()
        assertNull(state.pendingScheduleToOpenId)
    }

    @Test
    fun editingFromAnotherScreenOpensStraightIntoTheEditor() {
        val state = editRequest()
        show(state)

        composeTestRule.onNodeWithContentDescription("Save schedule").assertExists()
        composeTestRule.onNodeWithText("Post now").assertDoesNotExist()
        assertNull(state.pendingScheduleEditId)
    }

    @Test
    fun editingOpensTheEditorOnceSchedulesLoadAfterNavigation() {
        val state = editRequest()
        val schedules = mutableStateOf(emptyList<LiveScheduleSummary>())
        show(state, schedules)
        assertEquals("rent", state.pendingScheduleEditId)

        schedules.value = listOf(rent)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Save schedule").assertExists()
        assertNull(state.pendingScheduleEditId)
    }

    @Test
    @Config(qualifiers = WindowPresets.LARGE)
    fun editingOpensTheEditorInTheDetailPane() {
        val state = editRequest()
        show(state)

        composeTestRule.onNodeWithContentDescription("Save schedule").assertExists()
        composeTestRule.onNodeWithText("Post now").assertDoesNotExist()
    }
}
