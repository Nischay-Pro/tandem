package app.tandemforactual.ui.feature.rules

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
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
class PayeeCleanupConfirmationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val tesco =
        PayeeDuplicateGroup(
            "Tesco",
            "b",
            listOf(PayeeUsage("b", "POS TESCO #4521", 10), PayeeUsage("a", "POS TESCO 12/11", 3), PayeeUsage("c", "Tesco", 1)),
            emptyList(),
            safe = true,
        )
    private val shell =
        PayeeDuplicateGroup(
            "Shell",
            "s",
            listOf(PayeeUsage("s", "SHELL 001", 4), PayeeUsage("t", "SHELL 002", 2)),
            emptyList(),
            safe = true,
        )

    private fun show(
        groups: List<PayeeDuplicateGroup>,
        onConfirm: () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                MergeGroupsDialog(groups, enabled = true, onDismiss = {}, onConfirm = onConfirm)
            }
        }
    }

    @Test
    fun mergingOneGroupNamesThePayeeKeptAndCountsThoseMerged() {
        var merged = 0
        show(listOf(tesco)) { merged += 1 }
        composeTestRule.onNodeWithText("Merge into Tesco?").assertExists()
        composeTestRule.onNodeWithText("2 payees are merged into the ones kept", substring = true).assertExists()
        composeTestRule.onNodeWithText("Merge").performClick()
        assertEquals(1, merged)
    }

    @Test
    fun mergingSeveralGroupsCountsTheGroups() {
        show(listOf(tesco, shell)) {}
        composeTestRule.onNodeWithText("Merge 2 groups of payees?").assertExists()
        composeTestRule.onNodeWithText("3 payees are merged", substring = true).assertExists()
    }

    @Test
    fun removingUnusedPayeesAsksInADialogFirst() {
        var removed: List<Pair<String, String>>? = null
        val unused = listOf("a" to "Old gym", "b" to "Florist")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                UnusedPayeesCard(unused, enabled = true) { removed = it }
            }
        }
        composeTestRule.onNodeWithText("Remove 2 payees with no transactions").performClick()
        composeTestRule.onNodeWithText("Remove 2 payees with no transactions").performClick()
        assertNull(removed)
        composeTestRule.onNodeWithText("Remove 2 payees?").assertExists()
        composeTestRule.onNodeWithText("Keep payees").performClick()
        composeTestRule.onNodeWithText("Remove 2 payees?").assertDoesNotExist()
        assertNull(removed)

        composeTestRule.onNodeWithText("Remove 2 payees with no transactions").performClick()
        composeTestRule.onNodeWithText("Remove").performClick()
        assertEquals(unused, removed)
    }
}
