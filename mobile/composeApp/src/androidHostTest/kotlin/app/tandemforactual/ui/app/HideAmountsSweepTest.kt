package app.tandemforactual.ui.app

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** With Hide amounts on, no money screen shows a formatted amount, in text or to TalkBack. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HideAmountsSweepTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun moneyScreensMaskEveryAmountWhileHidden() {
        val leaks = sweep(hideAmounts = true)
        assertTrue(leaks.isEmpty(), "Amounts shown with Hide amounts on:\n" + leaks.joinToString("\n"))
    }

    @Test
    fun theSweepSeesAmountsWhileShown() {
        val shown = sweep(hideAmounts = false).map { it.substringBefore(':') }.toSet()
        val expected =
            listOf(
                AppRoute.CASH_FLOW,
                AppRoute.MONTHLY_REVIEW,
                AppRoute.CATEGORY_DETAIL,
                AppRoute.ACCOUNT_DETAIL,
                AppRoute.TRANSACTION_DETAIL,
            )
        assertTrue(expected.all { it.name in shown }, "shown on: $shown")
    }

    @Test
    fun whereItWentRowsOpenTheCategoryForTheMonth() {
        val state = AppState().apply { selectedBudgetId = "budget" }
        val opened = mutableListOf<AppRoute>()
        val navigation =
            AppNavigation(
                open = { opened += it },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        val session = monthWithRentPaid(state.selectedBudgetId, state.selectedMonthId)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                screenRegistry.getValue(AppRoute.MONTHLY_REVIEW)(sampleScreenContext(AppRoute.MONTHLY_REVIEW, state, session, navigation))
            }
        }
        composeTestRule.waitUntil(WAIT_MILLIS) { composeTestRule.onAllNodesWithText("Rent").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Rent").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(AppRoute.ACTIVITY_SEARCH), opened)
        val filters = state.activitySearchFilters.associate { it.field to it.value }
        assertEquals("rent", filters[ActivitySearchField.CATEGORY])
        assertEquals(state.selectedMonthId, filters[ActivitySearchField.DATE_MONTH])
    }

    private fun monthWithRentPaid(
        budgetId: String,
        monthId: String,
    ): TandemMobileSession {
        val database = databases.open()
        val rent =
            record("transaction", "rent-paid", json = "{}").copy(
                budgetId = budgetId,
                localJson = "{}",
                recordDate = "$monthId-01",
                accountId = "checking",
                categoryId = "rent",
                amountMinor = -120_000,
            )
        runBlocking { database.budgetRecordDao().put(rent) }
        return databases.track(TandemMobileSession(TandemApiClient(), database, { 0L })).apply {
            accountRecords = listOf(record("account", "checking", "Checking", "{}"))
            categoryGroupRecords = listOf(record("category_group", "essentials", "Essentials", "{}"))
            categoryRecords = listOf(record("category", "rent", "Rent", """{"cat_group":"essentials"}"""))
        }
    }

    private fun sweep(hideAmounts: Boolean): List<String> {
        val state =
            sampleState().apply {
                privacyModeEnabled = hideAmounts
                selectedTransactionIsLive = true
            }
        val database = databases.open()
        val body = """{"id":"t1","account":"checking","amount":-$BIG,"date":"2026-12-05"}"""
        val shownTransaction =
            record("transaction", "t1", json = body).copy(
                budgetId = state.selectedBudgetId,
                localJson = body,
                recordDate = "2026-12-05",
                accountId = "checking",
                amountMinor = -BIG,
            )
        runBlocking { database.budgetRecordDao().put(shownTransaction) }
        val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 0L }))
        val shown = mutableStateOf(SWEPT_ROUTES.first())
        composeTestRule.setContent {
            val route = shown.value
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                key(route) { screenRegistry.getValue(route)(sampleScreenContext(route, state, session)) }
            }
        }
        return SWEPT_ROUTES.flatMap { route ->
            composeTestRule.runOnIdle { shown.value = route }
            composeTestRule.waitForIdle()
            composeTestRule.settledTexts { visibleText() }.filter { FORMATTED_AMOUNT.containsMatchIn(it) }.map { "${route.name}: $it" }
        }
    }

    private fun visibleText(): List<String> =
        composeTestRule
            .onAllNodes(SemanticsMatcher("any node") { true })
            .fetchSemanticsNodes()
            .filter { SemanticsProperties.Selected !in it.config && SemanticsProperties.EditableText !in it.config }
            .flatMap { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription))
            }

    private companion object {
        const val WAIT_MILLIS = 5_000L
        val FORMATTED_AMOUNT = Regex("[$€£¥₹]\\s?\\d")
        val SWEPT_ROUTES =
            listOf(
                AppRoute.HOME,
                AppRoute.BUDGET,
                AppRoute.CATEGORY_GROUP,
                AppRoute.CATEGORY_DETAIL,
                AppRoute.SCHEDULES,
                AppRoute.ACCOUNTS,
                AppRoute.ACCOUNT_DETAIL,
                AppRoute.ACCOUNT_OPTIONS,
                AppRoute.CLOSED_ACCOUNTS,
                AppRoute.ACTIVITY,
                AppRoute.ACTIVITY_SEARCH,
                AppRoute.TRANSACTION_DETAIL,
                AppRoute.SYNC_CENTER,
                AppRoute.PENDING_CHANGES,
                AppRoute.CHANGE_HISTORY,
                AppRoute.REIMBURSEMENTS,
                AppRoute.DASHBOARDS,
                AppRoute.MONEY_FLOW,
                AppRoute.EXCHANGE_RATES,
                AppRoute.CASH_FLOW,
                AppRoute.MONTHLY_REVIEW,
                AppRoute.SPENDING_TRENDS,
                AppRoute.SPENDING_FORECAST,
                AppRoute.BILL_CALENDAR,
                AppRoute.SUBSCRIPTIONS,
                AppRoute.WHAT_IF,
                AppRoute.EXTRA_MONEY,
                AppRoute.PAYCHECK_PLANNER,
                AppRoute.DEBT_PAYOFF,
                AppRoute.GOAL_TIMELINE,
                AppRoute.RETIREMENT,
                AppRoute.SHARED_BILLS,
                AppRoute.SHARED_BILL,
                AppRoute.SHARED_BILL_PAYMENT,
                AppRoute.REPORTS,
                AppRoute.REPORT_DETAIL,
                AppRoute.CUSTOM_REPORTS,
            )
    }
}
