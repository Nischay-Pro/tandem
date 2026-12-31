package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewTransactionToolsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val failedMessage = "Tandem couldn’t update your templates on this device. Try again."

    @Test
    fun choosingAPayeeTurnsOnSaveAsTemplateWithoutMovingTheForm() {
        val state = AppState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    NewTransactionTools(state, session(), false, TransactionReceiptScanState()) {}
                    Text("Below the tools")
                }
            }
        }
        composeTestRule.onNodeWithText("Save as template").assertIsNotEnabled()
        val before = bounds("Below the tools")

        state.transactionAmount = "4.50"
        state.transactionPayee = "Corner Café"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Save as template").assertIsEnabled()
        assertEquals(before, bounds("Below the tools"))
        val right =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .boundsInRoot.right
        listOf("Split transaction", "Scan receipt", "Save as template").forEach { label ->
            val box = bounds(label)
            assertTrue(box.left >= 0f && box.right <= right, "$label runs past the edge: ends at ${box.right}, edge at $right")
        }

        composeTestRule.onNodeWithText("Save as template").performClick()
        composeTestRule.waitUntil(WAIT_MILLIS) { composeTestRule.onAllNodesWithText(failedMessage).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aTransferHasNoToolsButKeepsTheTemplateMessage() {
        val state = AppState()
        state.transactionType = TRANSFER
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NewTransactionTools(state, session(), false, TransactionReceiptScanState()) {}
            }
        }
        composeTestRule.onNodeWithText("Save as template").assertDoesNotExist()
        composeTestRule.onNodeWithText("Scan receipt").assertDoesNotExist()
    }

    @Test
    fun aTransferOffersNoSavedEntry() {
        val saved = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val template = TransactionTemplate("t", null, "Tesco", 2_480, false, null, null, null)
        runBlocking { saved.planning.saveTransactionTemplate("budget-1", template) }
        with(saved.planning) { databases.scope().observe("budget-1") }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column { NewTransactionTools(state, saved, false, TransactionReceiptScanState()) {} }
            }
        }
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodesWithText("Tesco", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        state.transactionType = TRANSFER
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tesco", substring = true).assertDoesNotExist()

        state.transactionType = INCOME
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tesco", substring = true).assertExists()
    }

    @Test
    fun wrappedTemplatesAreCentredAndRemovingOneReportsAFailure() {
        val state = AppState()
        val templates =
            listOf("Neighbourhood Grocery Market", "Corner Café", "Monthly gym membership").mapIndexed { index, payee ->
                TransactionTemplate("t$index", null, payee, 1_250L * (index + 1), false, null, null, null)
            }
        var succeeded: Boolean? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionTemplatesRow(state, session(), templates) { succeeded = it }
            }
        }
        val right =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .boundsInRoot.right
        val boxes =
            templates.map { template ->
                composeTestRule.onNodeWithText(template.payeeName, substring = true).fetchSemanticsNode().boundsInRoot
            }
        assertTrue(boxes.map { it.top }.distinct().size > 1, "the templates should wrap at this width")
        boxes.filter { box -> boxes.count { it.top == box.top } == 1 }.forEach { alone ->
            assertTrue(abs(alone.left - (right - alone.right)) <= 1f, "a lone chip sits at ${alone.left}..${alone.right} of $right")
        }

        composeTestRule.onNodeWithText("Corner Café", substring = true).performTouchInput { longClick() }
        composeTestRule.onNodeWithText("Remove").performClick()
        composeTestRule.waitUntil(WAIT_MILLIS) { succeeded != null }
        assertEquals(false, succeeded)
    }

    private fun session() = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun bounds(label: String) = composeTestRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
