package app.tandemforactual.ui.feature.checkup

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.ui.core.state.TransactionItem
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
class CheckupActionsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun copy(id: String) = HealthRow(id, "Bakery", "2026-11-20", -1_250, "Checking")

    private fun live(recordId: String) =
        TransactionItem("Bakery", "Food", "Nov 20", -1_250, "", account = "Checking", recordId = recordId, dateIso = "2026-11-20")

    @Test
    fun identicalCopiesEachResolveToADifferentTransaction() {
        val group = listOf(copy("x"), copy("y"), copy("z"))
        val transactions = listOf(live("device-1"), live("device-2"), live("device-3"))
        val resolved = group.map { transactionFor(it, group, transactions)?.recordId }
        assertEquals(listOf("device-1", "device-2", "device-3"), resolved)
    }

    @Test
    fun aCopyFoundByIdIsNeverGivenToASibling() {
        val group = listOf(copy("x"), copy("y"), copy("z"))
        val transactions = listOf(live("y"), live("device-1"), live("device-2"))
        assertEquals("y", transactionFor(group[1], group, transactions)?.recordId)
        assertEquals("device-1", transactionFor(group[0], group, transactions)?.recordId)
        assertEquals("device-2", transactionFor(group[2], group, transactions)?.recordId)
    }

    @Test
    fun aCopyWithNoTransactionLeftResolvesToNothing() {
        val group = listOf(copy("x"), copy("y"))
        assertNull(transactionFor(group[1], group, listOf(live("device-1"))))
    }

    @Test
    fun deletingAnUnusedPayeeAsksFirst() {
        val row = HealthRow("p1", "Old gym")
        var deleted: List<HealthRow>? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CheckupActionDialog(
                    HealthIssue(HealthIssueKind.UNUSED_PAYEES, listOf(row)) to row,
                    icon = null,
                    canOpen = false,
                    onDismiss = {},
                    onOpen = {},
                    onDelete = { deleted = it },
                    onIgnore = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Delete payee").performClick()
        assertNull(deleted)
        composeTestRule.onNodeWithText("Delete Old gym?").assertExists()
        composeTestRule.onNodeWithText("Keep payee").performClick()
        composeTestRule.onNodeWithText("Delete Old gym?").assertDoesNotExist()
        assertNull(deleted)

        composeTestRule.onNodeWithText("Delete payee").performClick()
        composeTestRule.onNodeWithText("Delete payee").performClick()
        assertEquals(listOf(row), deleted)
    }
}
