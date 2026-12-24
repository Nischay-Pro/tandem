package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.META_SEPARATOR_TAG
import app.tandemforactual.ui.design.rows.MetaLine
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.home.AccountsSummaryCard
import app.tandemforactual.ui.feature.transactions.components.TransactionSplitCard
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpokenNamesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)

    private fun transaction(amountMinorUnits: Long) =
        TransactionItem(
            payee = "Costco Gas",
            category = "Groceries",
            dateLabel = "May 14, 2026",
            amountMinorUnits = amountMinorUnits,
            icon = "C",
            account = "Checking",
            displaySettings = usd,
        )

    private fun themed(content: @Composable () -> Unit) =
        composeTestRule.setContent { TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() } }

    @Test
    fun aRowOutsideActivitySaysSpendingOrIncomeBeforeItsAmount() {
        themed {
            Column {
                TransactionRow(transaction(-1_245), privacyModeEnabled = false, onClick = {})
                TransactionRow(transaction(1_245), privacyModeEnabled = false, onClick = {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Spending, -$12.45").assertExists()
        composeTestRule.onNodeWithContentDescription("Income, +$12.45").assertExists()
    }

    @Test
    fun rowsInSelectionModeSayWhetherTheyAreSelected() {
        themed {
            Column {
                TransactionRow(transaction(-1_245), privacyModeEnabled = false, selectionMode = true, selected = true, onClick = {})
                TransactionRow(transaction(1_245), privacyModeEnabled = false, selectionMode = true, selected = false, onClick = {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Spending, -$12.45").assertIsSelected()
        composeTestRule.onNodeWithContentDescription("Income, +$12.45").assertIsNotSelected()
    }

    @Test
    fun anEmptyPickerIsNamedOnce() {
        themed { TransactionPickerRow("", "Choose payee", ConceptIcons.payee) {} }

        val spoken = composeTestRule.onNode(hasClickAction()).fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("Choose payee"), spoken)
    }

    @Test
    fun splitPartsWithoutACategoryAreToldApartByNumber() {
        val state =
            AppState().apply {
                transactionSplit =
                    TransactionSplitDraft(
                        listOf(SplitLine(1, "", "", ""), SplitLine(2, "", "", "")),
                    )
            }
        themed {
            WithNumberKeypad(state.budgetDisplaySettings) {
                TransactionSplitCard(state, navigation(), totalMinor = 5_000, onDismissKeypad = {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Remove Part 1").assertExists()
        composeTestRule.onNodeWithContentDescription("Remove Part 2").assertExists()
        composeTestRule.onNode(hasContentDescription("Part 1: Choose category") and hasClickAction()).assertExists()
        composeTestRule.onNode(hasContentDescription("Part 2: Choose category") and hasClickAction()).assertExists()
    }

    @Test
    fun theDotBetweenFactsIsNotReadAsASymbol() {
        themed { MetaLine(listOf({ Text("1,350.00 assigned") }, { Text("4 categories") })) }

        composeTestRule.onNodeWithTag(META_SEPARATOR_TAG, useUnmergedTree = true).assertExists()
        composeTestRule.onAllNodesWithText("·", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun theAccountsCardOnHomeReadsItsNameOnce() {
        val state = AppState()
        themed { AccountsSummaryCard(HomeModule.ACCOUNTS, state, navigation(), emptyList(), null) {} }

        val spoken = composeTestRule.onNodeWithText("Accounts").fetchSemanticsNode().config[SemanticsProperties.Text]
        assertEquals(1, spoken.count { it.text == "Accounts" })
    }

    private fun navigation() =
        AppNavigation(open = {
        }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
}
