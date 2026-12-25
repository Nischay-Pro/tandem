package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.BudgetMutationActions
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SendAgainActionTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
    private val unsure =
        pendingTransactionWrite(status = "uncertain").copy(
            operationId = "assign",
            recordType = "budget-mutation",
            lastErrorCode = SEND_INTERRUPTED_ERROR_CODE,
        )
    private val navigation =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )
    private var shown by mutableStateOf(true)

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (shown) {
                    BudgetMutationActions(
                        unsure,
                        null,
                        "Groceries",
                        AppState(),
                        session,
                        navigation,
                        rememberCoroutineScope(),
                    ) {}
                }
            }
        }
    }

    @Test
    fun sendAgainIsNotOfferedBeforeACheckFoundNoAnswer() {
        show()

        composeTestRule.onNodeWithText("Check Actual").assertExists()
        composeTestRule.onNodeWithText("Discard change").assertExists()
        composeTestRule.onNodeWithText("Send again").assertDoesNotExist()
    }

    @Test
    fun sendAgainAppearsAfterAnInconclusiveCheckAndGoesWhenThePageIsLeft() {
        show()
        session.budgetQueue.cannotTellOperationIds = setOf("assign")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Send again").assertExists()

        shown = false
        composeTestRule.waitForIdle()

        assertTrue(session.budgetQueue.cannotTellOperationIds.isEmpty())
    }
}
