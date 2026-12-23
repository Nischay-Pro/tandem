package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RejectedWriteScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val retried = mutableListOf<String>()

    private fun show(
        patchJson: String,
        errorCode: String = INVALID_REQUEST_ERROR_CODE,
    ) {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val rejected = pendingTransactionWrite(action = "CREATE", status = "rejected")
        session.pendingWrites = listOf(rejected.copy(patchJson = patchJson, lastErrorCode = errorCode))
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RejectedWriteScreen(
                    AppState().apply { selectedBudgetId = "budget-1" },
                    session,
                    navigation,
                    onRetry = { retried += it },
                    onDiscard = {},
                    liveTransactions = emptyList(),
                )
            }
        }
    }

    @Test
    fun aNewTransactionRefusedForItsWholeRecordCanBeSentAgain() {
        show("""{"id":"transaction-1","amount":-500}""")
        composeTestRule.onNodeWithText("New transaction").assertExists()
        composeTestRule.onNodeWithText("Actual didn’t add this. Review the details.").assertExists()
        composeTestRule.onNodeWithText("Deleted transaction").assertDoesNotExist()
        composeTestRule.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf("operation-1"), retried)
    }

    @Test
    fun otherRejectedTransactionsCanOnlyBeRemoved() {
        show("""{"amount":-500}""")
        assertOnlyRemove()
    }

    @Test
    fun aWholeRecordRefusedForItsAccountCanOnlyBeRemoved() {
        show("""{"id":"transaction-1","amount":-500}""", "account-closed")
        assertOnlyRemove()
    }

    @Test
    fun removingARejectedNewTransactionSaysItIsTheOnlyCopy() {
        show("""{"amount":-500}""")
        composeTestRule.onNodeWithText("Remove transaction").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Remove this transaction?").assertExists()
        composeTestRule.onNodeWithText("isn’t in Actual. Removing it deletes it from this device.", substring = true).assertExists()
        composeTestRule.onNodeWithText("Keep transaction").assertExists()
        composeTestRule.onNodeWithText("Actual kept the previous value", substring = true).assertDoesNotExist()
    }

    private fun assertOnlyRemove() {
        composeTestRule.onNodeWithText("Remove transaction").assertExists()
        composeTestRule.onNodeWithText("Try again").assertDoesNotExist()
    }
}
