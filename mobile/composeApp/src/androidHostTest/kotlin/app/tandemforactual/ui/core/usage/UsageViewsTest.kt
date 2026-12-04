package app.tandemforactual.ui.core.usage

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.RulesReferenceFilter
import app.tandemforactual.ui.core.state.matches
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_categories
import app.tandemforactual.ui.generated.resources.menu_rules
import app.tandemforactual.ui.generated.resources.menu_schedules
import app.tandemforactual.ui.generated.resources.sync_history_filter_transactions
import app.tandemforactual.ui.generated.resources.sync_value_none
import app.tandemforactual.ui.generated.resources.usage_current_balance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UsageViewsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun deleteDialogSaysCheckingAndHoldsConfirmUntilCountsArrive() {
        var usage by mutableStateOf<UsageState>(UsageState.Checking)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                DestructiveConfirmationDialog(
                    title = "Delete Coffee?",
                    message = "Its transactions lose this payee.",
                    confirmLabel = "Delete",
                    dismissLabel = "Keep payee",
                    enabled = !usage.isChecking,
                    content = { UsageSummary(usage, UsageSubject.PAYEE) },
                    onDismissRequest = {},
                    onConfirm = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Checking…").assertExists()
        composeTestRule.onNodeWithText("Delete").assertIsNotEnabled()

        usage = UsageState.Ready(RecordUsage(transactions = 1_204, rules = 0))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Checking…").assertDoesNotExist()
        composeTestRule.onNodeWithText("Transactions").assertExists()
        composeTestRule.onNodeWithText("1,204").assertExists()
        composeTestRule.onNodeWithText("None").assertExists()
        composeTestRule.onNodeWithText("Delete").assertIsEnabled()
    }

    @Test
    fun unavailableCountsSayWhyInsteadOfABareQuestion() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                UsageSummary(UsageState.Unavailable, UsageSubject.RULE)
            }
        }

        composeTestRule.onNodeWithText("Couldn’t count where this is used on this device.").assertExists()
    }

    @Test
    fun whereUsedLinksOnlyRowsWithSomethingToShow() {
        var openedTransactions = 0
        var openedRules = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    WhereUsedBody(
                        "Groceries",
                        UsageState.Ready(RecordUsage(transactions = 3, rules = 0)),
                        UsageSubject.CATEGORY,
                        links = UsageLinks(transactions = { openedTransactions += 1 }, rules = { openedRules += 1 }),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Everything in this budget that uses Groceries.").assertExists()
        composeTestRule.onNodeWithText("Transactions").assertHasClickAction().performClick()
        composeTestRule.onNodeWithText("Rules").assertHasNoClickAction()

        assertEquals(1, openedTransactions)
        assertEquals(0, openedRules)
    }

    @Test
    fun linesFollowWhatEachKindOfItemCanAffect() {
        val usage = RecordUsage(transactions = 2, rules = 1, childCategories = 4, schedules = 1, balanceMinor = -1_500)
        val balance: (Long) -> String = { "€$it" }
        val transactions = Res.string.sync_history_filter_transactions to "2".asUiText()
        val rules = Res.string.menu_rules to "1".asUiText()

        fun lines(
            subject: UsageSubject,
            from: RecordUsage = usage,
        ) = usageLines(from, subject, balance).map { it.title to it.value }

        assertEquals(listOf(transactions, rules), lines(UsageSubject.PAYEE))
        assertEquals(listOf(transactions, rules), lines(UsageSubject.CATEGORY))
        assertEquals(listOf(Res.string.budget_categories to "4".asUiText(), transactions, rules), lines(UsageSubject.CATEGORY_GROUP))
        assertEquals(listOf(Res.string.usage_current_balance to "€-1500".asUiText(), transactions, rules), lines(UsageSubject.ACCOUNT))
        assertEquals(listOf(transactions, rules), lines(UsageSubject.ACCOUNT, usage.copy(balanceMinor = null)))
        assertEquals(listOf(Res.string.menu_schedules to "1".asUiText()), lines(UsageSubject.RULE))
        assertEquals(listOf(Res.string.menu_schedules to uiText(Res.string.sync_value_none)), lines(UsageSubject.RULE, RecordUsage()))
    }

    @Test
    fun countsAreUnavailableWithoutALocalBudget() =
        runBlocking {
            assertEquals(UsageState.Unavailable, loadRecordUsage(null, "budget", UsageSubject.PAYEE, "payee"))
        }

    @Test
    fun rulesFilterMatchesIdsInConditionsListsAndActions() {
        val filter = RulesReferenceFilter(setOf("coffee"), "Using Coffee".asUiText())

        assertTrue(filter.matches(rule("""{"conditions":[{"field":"payee","value":"coffee"}],"actions":[]}""")))
        assertTrue(filter.matches(rule("""{"conditions":[{"field":"payee","value":["rent","coffee"]}]}""")))
        assertTrue(filter.matches(rule("""{"conditions":[],"actions":[{"field":"payee","value":"coffee"}]}""")))
        assertFalse(filter.matches(rule("""{"conditions":[{"field":"payee","value":"rent"}],"actions":["coffee"]}""")))
        assertFalse(filter.matches(rule("""{"conditions":[{"field":"amount","value":{"num1":1}}]}""")))
        assertFalse(filter.matches(rule("not json")))
    }

    private fun rule(json: String) =
        BudgetRecordEntity("b", "rule", "r", json, "rev", null, false, false, "g", null, null, null, null, null, null)
}
