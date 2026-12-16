package app.tandemforactual.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.BudgetMonthsView
import app.tandemforactual.ui.feature.budget.components.BudgetGroupListContext
import app.tandemforactual.ui.feature.budget.components.BudgetPinnedCategoriesSection
import app.tandemforactual.ui.feature.budget.components.BudgetReorderActions
import app.tandemforactual.ui.feature.budget.components.budgetMonthsTableItems
import app.tandemforactual.ui.feature.budget.components.rememberBudgetReorderState
import app.tandemforactual.ui.feature.budget.grid.BudgetGridIo
import app.tandemforactual.ui.feature.budget.grid.BudgetGridState
import app.tandemforactual.ui.feature.budget.grid.GridWrite
import app.tandemforactual.ui.feature.rules.BudgetRulesScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class PrivacyMaskTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val rent = LiveCategorySummary("rent", "Rent", 100_000L, -40_000L, 60_000L)
    private val bills = LiveCategoryGroupSummary("bills", "Bills", listOf(rent))

    private fun session() = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun masked(
        maskNames: Boolean,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames, content = content)
            }
        }
    }

    @Test
    fun ruleAmountsAreHiddenInPrivacyMode() {
        showRules(maskNames = false)

        composeTestRule.onNodeWithText("Amount is ••• · Payee is Corner Cafe").assertExists()
        composeTestRule.onNodeWithText("Set amount to •••").assertExists()
    }

    @Test
    fun ruleNamesAreMaskedWhenNamesAreHidden() {
        showRules(maskNames = true)

        composeTestRule.onNodeWithText("Amount is ••• · Payee is •••••").assertExists()
        composeTestRule.onNodeWithText("Corner Cafe", substring = true).assertDoesNotExist()
    }

    @Test
    fun essentialsMaskCategoryAndGroupNames() {
        val state = AppState().apply { privacyModeEnabled = true }
        masked(maskNames = true) {
            BudgetPinnedCategoriesSection(state, navigation, listOf(bills to rent), "pinned", pinnedExpanded = true, sectionSpacing = 8.dp)
        }

        composeTestRule.onNodeWithText("Rent").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bills").assertDoesNotExist()
        composeTestRule.onNodeWithText("$600.00", substring = true).assertDoesNotExist()
    }

    @Test
    fun monthsGridMasksCategoryAndGroupNames() {
        val state = AppState().apply { selectedMonthId = "2026-12" }
        val session = session()
        val months =
            BudgetMonthsView(
                listOf("2026-11", "2026-12"),
                emptyMap(),
                true,
                mutableStateOf(1f),
                BudgetGridState(),
                FakeGridIo,
                listOf("2026-11", "2026-12"),
            ) {}
        masked(maskNames = true) {
            val reorder = rememberBudgetReorderState("budget", "2026-12")
            val actions = BudgetReorderActions(state, session, rememberCoroutineScope(), listOf(bills), reorder)
            val context = BudgetGroupListContext(state, navigation, session, reorder, actions, true, false, false)
            LazyColumn { budgetMonthsTableItems(context, months, listOf(bills)) }
        }

        composeTestRule.onNodeWithText("Rent").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bills").assertDoesNotExist()
    }

    private fun showRules(maskNames: Boolean) =
        masked(maskNames) {
            BudgetRulesScreen(
                rules = listOf(record("rule", "r1", RULE_JSON)),
                accountRecords = emptyList(),
                categoryRecords = emptyList(),
                categoryGroupRecords = emptyList(),
                payeeRecords = listOf(record("payee", "p1", """{"id":"p1","name":"Corner Cafe"}""", "Corner Cafe")),
                scheduleRecords = emptyList(),
                displaySettings = usd,
                canAddRules = false,
                onOpenRule = {},
                hideAmounts = true,
            )
        }

    private fun record(
        type: String,
        id: String,
        json: String,
        name: String? = null,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = type,
        recordId = id,
        remoteJson = json,
        remoteRevision = null,
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "1",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )

    private object FakeGridIo : BudgetGridIo {
        override val editable = false

        override fun format(amountMinor: Long) = amountMinor.toString()

        override fun parse(text: String): Long? = text.toLongOrNull()

        override fun write(writes: List<GridWrite>) = Unit

        override fun showMonth(monthId: String) = Unit

        override fun copy(text: String) = Unit

        override fun paste(): String? = null
    }

    private companion object {
        const val RULE_JSON =
            """{"id":"r1","conditions":[{"field":"amount","op":"is","value":-1250},{"field":"payee","op":"is","value":"p1"}],""" +
                """"actions":[{"field":"amount","op":"set","value":300}]}"""
    }
}
