package app.tandemforactual.ui.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.ExperienceSettings
import app.tandemforactual.ui.core.state.FinancialGoal
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.encodeExperienceSettings
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * With Hide names too on, no main screen shows or speaks a payee, account, category or group name.
 * Pickers, editors and the transaction form keep names on purpose and are not in [SWEPT_ROUTES].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h2400dp")
class HideNamesSweepTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun mainScreensKeepEveryNameOutOfTextAndSpeechWhileHidden() {
        val leaks = sweep(hideNames = true)
        assertTrue(leaks.isEmpty(), "Names shown with Hide names too on: " + leaks.joinToString("; "))
    }

    @Test
    fun theSweepSeesNamesWhileShown() {
        val found = sweep(hideNames = false)
        val shown = found.map { it.substringBefore(':') }.toSet()
        val expected =
            listOf(
                AppRoute.HOME,
                AppRoute.BUDGET,
                AppRoute.CATEGORY_GROUP,
                AppRoute.ACCOUNTS,
                AppRoute.ACCOUNT_DETAIL,
                AppRoute.ACCOUNT_OPTIONS,
                AppRoute.ACTIVITY,
                AppRoute.MONTHLY_REVIEW,
                AppRoute.SCHEDULES,
                AppRoute.TAGS,
            )
        assertTrue(expected.all { it.name in shown }, "shown on: $shown")
        assertTrue(found.any { "Marisol" in it }, "no note seen: $found")
    }

    private fun sweep(hideNames: Boolean): List<String> {
        val state =
            sampleState().apply {
                privacyModeEnabled = hideNames
                privacyMaskNames = hideNames
                selectedTransactionIsLive = true
                experienceSettingsJson =
                    encodeExperienceSettings(mapOf(selectedBudgetId to ExperienceSettings(selectedGoals = FinancialGoal.entries.toSet())))
            }
        val database = databases.open()
        val tag = record("tag", "tag-1", json = """{"id":"tag-1","tag":"maria-rent"}""").copy(budgetId = "budget")
        runBlocking { database.budgetRecordDao().put(tag) }
        val session =
            databases.track(TandemMobileSession(TandemApiClient(), database, { 0L })).apply {
                isLoadingSelectedBudgetMonth = false
                accountRecords =
                    listOf(
                        record("account", "checking", LONG_ACCOUNT, """{"note":"$SAMPLE_NOTE"}"""),
                        record("account", "card", CARD_ACCOUNT, "{}"),
                        record("account", "savings", SAVINGS_ACCOUNT, "{}"),
                    )
                categoryGroupRecords = listOf(record("category_group", "essentials", LONG_GROUP, "{}"))
                categoryRecords =
                    listOf(
                        record("category", "groceries", LONG_CATEGORY, """{"cat_group":"essentials","note":"$SAMPLE_NOTE"}"""),
                        record("category", "rent", "Rent", """{"cat_group":"essentials"}"""),
                    )
                payeeRecords = listOf(record("payee", "costco", LONG_PAYEE, "{}"))
            }
        runBlocking { session.planning.saveSavingsGoal("budget", SavingsGoal("trip", GOAL_NAME, 500_000, "USD")) }
        session.planning.sharedBills =
            listOf(SharedBill("rent", BILL_NAME, "rent-shared", listOf(SharedBillMember("Maria", "maria", 60_000)), startMonth = "2026-01"))
        val shown = mutableStateOf(SWEPT_ROUTES.first())
        composeTestRule.setContent {
            val route = shown.value
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                CompositionLocalProvider(LocalMaskNames provides (state.privacyModeEnabled && state.privacyMaskNames)) {
                    key(route) { screenRegistry.getValue(route)(sampleScreenContext(route, state, session)) }
                }
            }
        }
        return SWEPT_ROUTES.flatMap { route ->
            composeTestRule.runOnIdle { shown.value = route }
            composeTestRule.waitForIdle()
            if (route == AppRoute.TAGS) {
                composeTestRule.waitUntil(10_000) { composeTestRule.onAllNodesWithText("1 tag").fetchSemanticsNodes().isNotEmpty() }
            }
            composeTestRule.settledTexts { visibleText() }.filter { text -> NAMES.any { it in text } }.map { "${route.name}: $it" }
        }
    }

    private fun visibleText(): List<String> =
        composeTestRule
            .onAllNodes(SemanticsMatcher("any node") { true })
            .fetchSemanticsNodes()
            .filter { SemanticsProperties.EditableText !in it.config }
            .flatMap { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { "text ${it.text}" } +
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        .orEmpty()
                        .map { "spoken $it" } +
                    listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription)).map { "state $it" }
            }

    private companion object {
        val NAMES =
            listOf(
                "Marisol",
                "maria-rent",
                SCHEDULE_NAME,
                GOAL_NAME,
                BILL_NAME,
                LONG_ACCOUNT,
                LONG_GROUP,
                LONG_CATEGORY,
                LONG_PAYEE,
                CARD_ACCOUNT,
                SAVINGS_ACCOUNT,
            )
        val SWEPT_ROUTES =
            listOf(
                AppRoute.HOME,
                AppRoute.BUDGET,
                AppRoute.CATEGORY_GROUP,
                AppRoute.CATEGORY_DETAIL,
                AppRoute.SCHEDULES,
                AppRoute.TAGS,
                AppRoute.ACCOUNTS,
                AppRoute.ACCOUNT_DETAIL,
                AppRoute.ACCOUNT_OPTIONS,
                AppRoute.CLOSED_ACCOUNTS,
                AppRoute.ACTIVITY,
                AppRoute.ACTIVITY_SEARCH,
                AppRoute.SYNC_CENTER,
                AppRoute.PENDING_CHANGES,
                AppRoute.CONFLICT_INBOX,
                AppRoute.UNCERTAIN_WRITE,
                AppRoute.CHANGE_HISTORY,
                AppRoute.REIMBURSEMENTS,
                AppRoute.DASHBOARDS,
                AppRoute.MONEY_FLOW,
                AppRoute.CASH_FLOW,
                AppRoute.MONTHLY_REVIEW,
                AppRoute.SPENDING_TRENDS,
                AppRoute.SPENDING_FORECAST,
                AppRoute.BILL_CALENDAR,
                AppRoute.SUBSCRIPTIONS,
                AppRoute.REPORTS,
                AppRoute.REPORT_DETAIL,
                AppRoute.CUSTOM_REPORTS,
                AppRoute.BANK_CONNECTIONS,
                AppRoute.SETTINGS,
                AppRoute.NOTIFICATIONS,
                AppRoute.SECURITY_PRIVACY,
            )
    }
}
