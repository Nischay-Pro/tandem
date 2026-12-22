package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReplacedBudgetWriteScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun aNeverSentDeleteCanBeRemovedAndSaysActualNeverGotIt() {
        assertEquals("operation-1", removeAfterWarning(pendingTransactionWrite(action = "DELETE"), "Actual never got it."))
    }

    @Test
    fun anUnconfirmedEditWarnsThatActualMayHaveIt() {
        assertEquals("operation-1", removeAfterWarning(pendingTransactionWrite(status = "uncertain"), "Actual may already have saved it."))
    }

    @Test
    fun discardingATriedBudgetChangeWarnsThatActualMayHaveIt() {
        show {
            DiscardBudgetMutationDialog(
                operation = pendingTransactionWrite(),
                itemName = "Groceries",
                mayBeInActual = true,
                dropped = listOf("Assign $5.00 to Groceries"),
                offReason = null,
                onDismiss = {},
                onConfirm = {},
            )
        }

        composeTestRule.onNodeWithText("Actual may already have saved it.", substring = true).assertExists()
    }

    @Test
    fun onlyATransactionOrScheduleChangeOfAReplacedBudgetOpensHere() {
        val state = AppState().apply { selectedConflictOperationId = "operation-1" }
        session.pendingWrites = listOf(pendingTransactionWrite())
        assertNull(selectedReplacedBudgetWrite(state, session))

        session.replacedBudgets.report("budget-1", "file_has_reset")

        assertEquals("operation-1", selectedReplacedBudgetWrite(state, session)?.operationId)
        session.pendingWrites = listOf(pendingTransactionWrite().copy(recordType = "budget-mutation"))
        assertNull(selectedReplacedBudgetWrite(state, session))
    }

    private fun removeAfterWarning(
        operation: OutboxOperationEntity,
        warning: String,
    ): String? {
        var removed: String? = null
        show { ReplacedBudgetWriteScreen(operation, AppState(), session, navigation, emptyList(), emptyList()) { removed = it } }

        composeTestRule.onNodeWithText("Remove edit").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText(warning, substring = true).assertExists()
        composeTestRule.onAllNodesWithText("Remove edit")[1].performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        return removed
    }

    private fun show(content: @Composable () -> Unit) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
}
