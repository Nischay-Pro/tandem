package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A schedule that couldn't be sent is nowhere but in the saved change, so its entry shows what was typed. */
@RunWith(RobolectricTestRunner::class)
class RejectedScheduleCreateTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState().apply { selectedBudgetId = "budget-1" }

    private fun show(
        fields: String,
        maskNames: Boolean = false,
    ) {
        val session =
            TandemMobileSession(TandemApiClient(), null, { 0L }).apply {
                payeeRecords = listOf(record("payee", "bakery", "Corner Bakery"))
            }
        val rejected =
            pendingTransactionWrite(action = CREATE_ACTION, status = "rejected").copy(
                recordType = SCHEDULE_ACTION_RECORD,
                recordId = "schedule-1",
                patchJson = """{"name":"Weekly bread","fields":$fields}""",
                lastErrorCode = INVALID_REQUEST_ERROR_CODE,
            )
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    ScheduleChangeReviewScreen(rejected, state, session, navigation, {})
                }
            }
        }
    }

    private fun assertShown(text: String) = composeTestRule.onNodeWithText(text, substring = true).assertExists()

    private fun assertHidden(text: String) = composeTestRule.onNodeWithText(text, substring = true).assertDoesNotExist()

    @Test
    fun aRefusedNewScheduleShowsItsNamePayeeAmountAndDate() {
        show("""{"payeeId":"bakery","amountMinor":-4200,"date":"2027-01-08"}""")
        assertShown("Weekly bread")
        assertShown("Corner Bakery · ${state.maskedCurrency(-4200)} · ${formatLiveDate("2027-01-08")}")
    }

    @Test
    fun aRepeatingRangeForAPayeeActualDoesNotHaveShowsBothAmountsAndItsStart() {
        show("""{"payeeId":"gone","amountRangeMinor":{"num1":-4200,"num2":-5100},"date":{"start":"2027-01-08"}}""")
        val amounts = "${state.maskedCurrency(-4200)} – ${state.maskedCurrency(-5100)}"
        assertShown("New payee · $amounts · ${formatLiveDate("2027-01-08")}")
        assertHidden("gone")
    }

    @Test
    fun hiddenNamesStayHiddenInARefusedNewSchedule() {
        show("""{"payeeId":"bakery","amountMinor":-4200,"date":"2027-01-08"}""", maskNames = true)
        assertHidden("Weekly bread")
        assertHidden("Corner Bakery")
    }

    @Test
    fun hiddenAmountsStayHiddenInARefusedNewSchedule() {
        state.privacyModeEnabled = true
        show("""{"payeeId":"bakery","amountMinor":-4200,"date":"2027-01-08"}""")
        assertShown("Corner Bakery")
        assertHidden("42")
    }
}
