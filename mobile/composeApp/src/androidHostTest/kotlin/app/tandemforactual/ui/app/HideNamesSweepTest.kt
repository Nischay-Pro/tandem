package app.tandemforactual.ui.app

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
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
                AppRoute.TRANSACTION_DETAIL,
                AppRoute.MONTHLY_REVIEW,
                AppRoute.SCHEDULES,
                AppRoute.TAGS,
                AppRoute.SHARED_BILL,
                AppRoute.SHARED_BILLS,
                AppRoute.DEBT_PAYOFF,
                AppRoute.MANAGE_PAYEES,
            )
        assertTrue(expected.all { it.name in shown }, "shown on: $shown")
        assertTrue(found.any { "Marisol" in it }, "no note seen: $found")
        assertTrue(found.any { IMPORTED_PAYEE in it }, "no payee text seen: $found")
    }

    @Test
    fun everyRouteIsSweptOrListedAsNotShowingNames() {
        val forgotten = AppRoute.entries - SWEPT_ROUTES.toSet() - NOT_SWEPT_ROUTES.toSet()
        assertTrue(forgotten.isEmpty(), "A new page must be swept for names, or listed in NOT_SWEPT_ROUTES: $forgotten")
    }

    private fun sweep(hideNames: Boolean): List<String> {
        val state =
            sampleState().apply {
                privacyModeEnabled = hideNames
                privacyMaskNames = hideNames
                selectedTransactionIsLive = true
                selectedSharedBillId = "rent"
                selectedSharedBillMemberTag = "maria"
                experienceSettingsJson =
                    encodeExperienceSettings(mapOf(selectedBudgetId to ExperienceSettings(selectedGoals = FinancialGoal.entries.toSet())))
            }
        val database = databases.open()
        val tag = record("tag", "tag-1", json = """{"id":"tag-1","tag":"maria-rent"}""").copy(budgetId = "budget")
        val split = splitTransaction(state.selectedBudgetId)
        runBlocking {
            database.budgetRecordDao().put(tag)
            database.budgetRecordDao().put(split)
        }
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
                transactionRecords = listOf(split)
            }
        seedPlanning(session)
        val shown = mutableStateOf(SWEPT_ROUTES.first())
        composeTestRule.setContent {
            val route = shown.value
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                CompositionLocalProvider(LocalMaskNames provides (state.privacyModeEnabled && state.privacyMaskNames)) {
                    key(route) {
                        val context = sampleScreenContext(route, state, session)
                        screenRegistry.getValue(route)(context)
                        BasicText(appHeaderTitle(route, state, context.liveAccounts, context.liveBudgetMonth, null))
                    }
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

    /** The transaction the detail page shows: split over two categories, with the payee text the bank sent. */
    private fun splitTransaction(budgetId: String): BudgetRecordEntity {
        val body =
            """{"id":"t1","account":"checking","amount":-9000,"date":"2026-12-05","is_parent":true,""" +
                """"importedPayee":"$IMPORTED_PAYEE","subtransactions":[""" +
                """{"id":"t1-food","category":"groceries","amount":-6000},{"id":"t1-rent","category":"rent","amount":-3000}]}"""
        return record("transaction", "t1", json = body).copy(
            budgetId = budgetId,
            localJson = body,
            recordDate = "2026-12-05",
            accountId = "checking",
            amountMinor = -9_000,
            isParent = true,
        )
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
                    listOfNotNull(
                        node.config.getOrNull(SemanticsProperties.StateDescription),
                        node.config.getOrNull(SemanticsProperties.PaneTitle),
                        node.config.getOrNull(SemanticsActions.OnClick)?.label,
                    ).map { "state $it" }
            }

    private companion object {
        const val IMPORTED_PAYEE = "Corner Bakery Card 4471"
        val NAMES =
            listOf(
                IMPORTED_PAYEE,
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
        val NOT_SWEPT_ROUTES =
            listOf(
                AppRoute.STARTUP,
                AppRoute.WELCOME,
                AppRoute.SERVER_ADDRESS,
                AppRoute.SIGN_IN,
                AppRoute.BUDGET_CHOOSER,
                AppRoute.SWITCH_BUDGET,
                AppRoute.LOCAL_SERVER_ADDRESS,
                AppRoute.BUDGET_UNLOCK,
                AppRoute.FIRST_SYNC,
                AppRoute.PERMISSIONS,
                AppRoute.SETUP_COMPLETE,
                AppRoute.PERSONALIZE,
                AppRoute.NEW_TRANSACTION,
                AppRoute.EDIT_TRANSACTION,
                AppRoute.CHOOSE_PAYEE,
                AppRoute.CHOOSE_CATEGORY,
                AppRoute.PLANNING_RECOVERY_KEY,
                AppRoute.APP_PERMISSIONS,
                AppRoute.ABOUT,
                AppRoute.MERCHANT_ICON_LICENSES,
                AppRoute.RETIREMENT_SETUP,
                AppRoute.RESIDENCE,
                AppRoute.RESIDENCE_PERIOD,
                AppRoute.RELOCATION,
                AppRoute.PUBLIC_PENSIONS,
                AppRoute.SHARED_BILL_EDIT,
                AppRoute.EXCHANGE_RATES,
                AppRoute.HOUSEHOLD_SETUP,
            )
        val SWEPT_ROUTES =
            listOf(
                AppRoute.HOME,
                AppRoute.BUDGET,
                AppRoute.CATEGORY_GROUP,
                AppRoute.CATEGORY_DETAIL,
                AppRoute.SCHEDULES,
                AppRoute.TAGS,
                AppRoute.SHARED_BILL,
                AppRoute.SHARED_BILLS,
                AppRoute.DEBT_PAYOFF,
                AppRoute.MANAGE_PAYEES,
                AppRoute.ACCOUNTS,
                AppRoute.ACCOUNT_DETAIL,
                AppRoute.ACCOUNT_OPTIONS,
                AppRoute.CLOSED_ACCOUNTS,
                AppRoute.ACTIVITY,
                AppRoute.ACTIVITY_SEARCH,
                AppRoute.TRANSACTION_DETAIL,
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
                AppRoute.YEAR_REVIEW,
                AppRoute.HOME_LAYOUT,
                AppRoute.BUDGET_RULES,
                AppRoute.CONFLICT_REVIEW,
                AppRoute.APPEARANCE,
                AppRoute.BUDGET_PREFERENCES,
                AppRoute.SYNC_PREFERENCES,
                AppRoute.SERVER_DEVICE,
                AppRoute.HOUSEHOLD,
                AppRoute.RETAIL_ORDERS,
                AppRoute.PAYCHECK_PLANNER,
                AppRoute.CRYPTO_HOLDINGS,
                AppRoute.RECEIPT_PHOTOS,
                AppRoute.CONNECTED_SERVICES,
                AppRoute.WATCH,
                AppRoute.AUTOMATION,
                AppRoute.LOCAL_DATA,
                AppRoute.EXPORT,
                AppRoute.CUSTOM_REPORT,
                AppRoute.SHARED_BILL_PAYMENT,
                AppRoute.SHARED_BILL,
                AppRoute.SHARED_BILLS,
                AppRoute.GOAL_TIMELINE,
                AppRoute.EXTRA_MONEY,
                AppRoute.WHAT_IF,
                AppRoute.RETIREMENT_LIMITS,
                AppRoute.RRSP_ROOM,
                AppRoute.RETIREMENT_MATCH,
                AppRoute.RETIREMENT,
                AppRoute.DEBT_PAYOFF,
                AppRoute.REVIEW_TRANSACTIONS,
                AppRoute.DATA_HEALTH,
                AppRoute.MANAGE_PAYEES,
            )
    }
}

private fun seedPlanning(session: TandemMobileSession) {
    runBlocking {
        session.planning.saveSavingsGoal("budget", SavingsGoal("trip", GOAL_NAME, 500_000, "USD"))
        session.planning.saveRetirementProfile("budget", RetirementProfile(Rrsp.id, accountIds = listOf("checking")))
    }
    session.planning.sharedBills =
        listOf(SharedBill("rent", BILL_NAME, "rent-shared", listOf(SharedBillMember("Maria", "maria", 60_000)), startMonth = "2026-01"))
}
