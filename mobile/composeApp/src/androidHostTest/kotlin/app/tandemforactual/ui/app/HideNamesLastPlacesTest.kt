package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.orders.OrderCharge
import app.tandemforactual.data.orders.OrderMatch
import app.tandemforactual.data.orders.OrderMatchKind
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.RetailCharge
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.bank.simplefin.SimpleFin
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.importing.StatementImportDraft
import app.tandemforactual.ui.core.importing.StatementRowAction
import app.tandemforactual.ui.core.importing.reviewStatement
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.LoanPayment
import app.tandemforactual.ui.feature.accounts.LoanPaymentAttempt
import app.tandemforactual.ui.feature.accounts.LoanPaymentSheet
import app.tandemforactual.ui.feature.accounts.PendingLoanPayments
import app.tandemforactual.ui.feature.accounts.StatementImportCallbacks
import app.tandemforactual.ui.feature.accounts.StatementReviewSection
import app.tandemforactual.ui.feature.activity.SavedActivitySearch
import app.tandemforactual.ui.feature.activity.activityFilters
import app.tandemforactual.ui.feature.activity.components.ActivitySavedSearchControls
import app.tandemforactual.ui.feature.activity.components.ActivitySearchFilterChips
import app.tandemforactual.ui.feature.activity.components.SaveActivitySearchState
import app.tandemforactual.ui.feature.activity.toSavedSearch
import app.tandemforactual.ui.feature.banking.LinkBankAccountDialog
import app.tandemforactual.ui.feature.banking.UnlinkBankDialog
import app.tandemforactual.ui.feature.budget.components.HideConfirmationDialog
import app.tandemforactual.ui.feature.checkup.CheckupActionDialog
import app.tandemforactual.ui.feature.reports.CustomReportDrillSource
import app.tandemforactual.ui.feature.reports.ReportLegend
import app.tandemforactual.ui.feature.reports.ReportNames
import app.tandemforactual.ui.feature.reports.ReportTable
import app.tandemforactual.ui.feature.reports.openCustomReportActivity
import app.tandemforactual.ui.feature.reports.reportSeries
import app.tandemforactual.ui.feature.retirement.RetirementScreen
import app.tandemforactual.ui.feature.rules.MergeGroupsDialog
import app.tandemforactual.ui.feature.rules.MergePayeesDialog
import app.tandemforactual.ui.feature.rules.PayeeGroupCard
import app.tandemforactual.ui.feature.rules.PayeeRuleSuggestionsCard
import app.tandemforactual.ui.feature.rules.RuleOwnedByScheduleNotice
import app.tandemforactual.ui.feature.rules.UnusedPayeesCard
import app.tandemforactual.ui.feature.rules.rememberManagePayeeState
import app.tandemforactual.ui.feature.sharedbills.DeleteSharedBillDialog
import app.tandemforactual.ui.feature.sharedbills.RemovePaymentDialog
import app.tandemforactual.ui.feature.sharedbills.SuggestedPayments
import app.tandemforactual.ui.feature.sync.NewerScheduleChangeScreen
import app.tandemforactual.ui.feature.sync.RejectedWriteScreen
import app.tandemforactual.ui.feature.sync.ReplacedBudgetWriteScreen
import app.tandemforactual.ui.feature.sync.ScheduleChangeReviewScreen
import app.tandemforactual.ui.feature.sync.SyncCenterWork
import app.tandemforactual.ui.feature.sync.SyncNeedsReviewSection
import app.tandemforactual.ui.feature.sync.UncertainWriteDetailsScreen
import app.tandemforactual.ui.feature.transactions.components.TransactionTemplatesRow
import app.tandemforactual.ui.feature.transactions.orders.OrderMatchRows
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PAYEE = "Corner Bakery"
private const val OTHER_PAYEE = "Harbour Pharmacy"
private const val CATEGORY = "Dining out"
private const val ACCOUNT = "Rainy day savings"
private const val BANK_TEXT = "CORNER BAKERY"
private const val SOURCE_ACCOUNT = "Everyday checking"
private const val TAG = "lisbon-trip"
private const val DAY = "Saturday 5 December"

/** With Hide names too on, what asks or warns says which entry it means without a name. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class HideNamesLastPlacesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newDatabase()

    private val session = TandemMobileSession(TandemApiClient(), database, { 0L })

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val state =
        AppState().apply {
            selectedBudgetId = "budget-1"
            privacyModeEnabled = true
            privacyMaskNames = true
        }

    private val schedule = LiveScheduleSummary("s1", PAYEE, "2026-12-05", "\"2026-12-05\"", null, null, null, -4_200, null, "is", true)

    private val scheduleWrite =
        pendingTransactionWrite(status = "rejected").copy(recordType = SCHEDULE_ACTION_RECORD, recordId = "s1", action = SKIP_ACTION)

    private val transaction = TransactionItem(PAYEE, "", DAY, -4_200, "", recordId = "transaction-1")

    @After
    fun close() = database.close()

    @Test
    fun mergingDuplicatePayeesCountsWhatMovesInsteadOfNamingThem() {
        val members = listOf(PayeeUsage("bakery", PAYEE, 4), PayeeUsage("copy", OTHER_PAYEE, 12))
        show { MergeGroupsDialog(listOf(PayeeDuplicateGroup(PAYEE, "bakery", members, emptyList(), true)), true, {}, {}) }

        assertNoNames()
        assertShown("12 transactions")
    }

    @Test
    fun mergingPayeesShowsWhereTheFirstIsUsed() {
        show {
            MergePayeesDialog(
                rememberManagePayeeState("budget-1"),
                "bakery" to PAYEE,
                "pharmacy" to OTHER_PAYEE,
                state,
                session,
                rememberCoroutineScope(),
            )
        }

        composeTestRule.waitUntil(10_000) { composeTestRule.onAllNodesWithText("Transactions").fetchSemanticsNodes().isNotEmpty() }
        assertNoNames()
    }

    @Test
    fun deletingAnUnusedPayeeFromTheCheckUpDoesNotNameIt() {
        val row = HealthRow("bakery", PAYEE)
        show {
            CheckupActionDialog(HealthIssue(HealthIssueKind.UNUSED_PAYEES, listOf(row)) to row, false, {}, {}, {}, {})
        }
        assertNoNames()

        composeTestRule.onNodeWithText("Delete payee").performClick()

        assertNoNames()
    }

    @Test
    fun aTransactionTemplateAndItsRemovalDoNotNameThePayee() {
        val template = TransactionTemplate("t1", "bakery", PAYEE, -4_200, false, null, null, null)
        show { TransactionTemplatesRow(state, session, listOf(template)) {} }
        assertNoNames()

        composeTestRule.onNodeWithText(MASKED_NAME, substring = true).performTouchInput { longClick() }

        composeTestRule.onNodeWithText("Keep", substring = true).assertExists()
        assertNoNames()
    }

    @Test
    fun rowsThatNeedReviewDoNotNameAnything() {
        session.payeeRecords = listOf(named("payee", "bakery", OTHER_PAYEE))
        session.categoryRecords = listOf(named("category", "dining", CATEGORY))
        val edit = pendingTransactionWrite(status = "rejected").copy(patchJson = """{"payee":"bakery","category":"dining"}""")
        val work = SyncCenterWork(listOf(edit), emptyList(), emptyList(), emptyList(), listOf(scheduleWrite), emptyList(), emptyList())
        show { SyncNeedsReviewSection(work, 2, state, session, navigation, listOf(transaction), null, listOf(schedule)) }

        assertNoNames()
    }

    @Test
    fun aNewerScheduleChangeDoesNotNameTheSchedule() {
        show { NewerScheduleChangeScreen(scheduleWrite, state, session, navigation, listOf(schedule), {}) }

        assertNoNames()
    }

    @Test
    fun aRefusedScheduleChangeDoesNotNameTheSchedule() {
        session.scheduleRecords = listOf(named("schedule", "s1", PAYEE))
        show { ScheduleChangeReviewScreen(scheduleWrite, state, session, navigation, {}) }

        assertNoNames()
    }

    @Test
    fun theRuleOwnedByAScheduleNoticeDoesNotNameIt() {
        show { RuleOwnedByScheduleNotice("s1", listOf(named("schedule", "s1", PAYEE)), {}) }

        assertNoNames()
    }

    @Test
    fun removingARejectedEditSaysItsDayInsteadOfItsPayee() {
        session.pendingWrites = listOf(pendingTransactionWrite(status = "rejected"))
        show { RejectedWriteScreen(state, session, navigation, {}, {}, listOf(transaction)) }

        composeTestRule.onNodeWithText("Remove", substring = true).performScrollTo().performClick()

        assertNoNames()
        assertShown("$MASKED_NAME · $DAY")
    }

    @Test
    fun removingAnUnconfirmedEditSaysItsDayInsteadOfItsPayee() {
        val write = pendingTransactionWrite(status = "uncertain")
        show { UncertainWriteDetailsScreen(state, write, transaction, true, true, null, false, {}, {}, {}, {}, {}, {}) }

        composeTestRule.onNodeWithText("Remove", substring = true).performScrollTo().performClick()

        assertNoNames()
        assertShown("$MASKED_NAME · $DAY")
    }

    @Test
    fun removingAChangeOfAReplacedBudgetSaysItsDayInsteadOfItsPayee() {
        val write = pendingTransactionWrite(status = "queued")
        show { ReplacedBudgetWriteScreen(write, state, session, navigation, listOf(transaction), emptyList(), {}) }

        composeTestRule.onNodeWithText("Remove", substring = true).performScrollTo().performClick()

        assertNoNames()
        assertShown("$MASKED_NAME · $DAY")
    }

    @Test
    fun hidingSaysHowMuchGoesInsteadOfWhat() {
        show { HideConfirmationDialog(true, CATEGORY, group = true, hint = { "3 categories" }, onDismissRequest = {}, onConfirm = {}) }

        assertNoNames()
        assertShown("3 categories")
    }

    @Test
    fun deletingASharedBillCountsItsPeople() {
        val people = listOf(SharedBillMember("Maria", "maria", 60_000), SharedBillMember("Sam", "sam", 60_000))
        show { DeleteSharedBillDialog(SharedBill("bill", CATEGORY, "shared", people, startMonth = "2026-01"), {}, {}) }

        assertNoNames()
        assertShown("2 people")
    }

    @Test
    fun unusedPayeesAreOnlyCounted() {
        show { UnusedPayeesCard(listOf("bakery" to PAYEE, "pharmacy" to OTHER_PAYEE), true) {} }

        assertNoNames()
    }

    @Test
    fun aDuplicateGroupSaysWhichPayeeStaysByItsCount() {
        val members = listOf(PayeeUsage("bakery", PAYEE, 4), PayeeUsage("copy", OTHER_PAYEE, 12))
        show { PayeeGroupCard(PayeeDuplicateGroup(PAYEE, "bakery", members, listOf(BANK_TEXT), true), members, true, {}, {}) }

        assertNoNames()
        assertShown("$MASKED_NAME · 4 transactions")
    }

    @Test
    fun aRuleSuggestionNamesNeitherTheBankTextNorThePayee() {
        putTransactions("""{"importedPayee":"$BANK_TEXT 001"}""", """{"importedPayee":"$BANK_TEXT 002"}""")
        show { PayeeRuleSuggestionsCard(listOf("bakery" to PAYEE), emptySet(), true, state, session, rememberCoroutineScope()) }

        awaitText(MASKED_NAME)
        assertNoNames()
        assertShown("Show names to add this rule.")
        val texts = composeTestRule.spokenTexts()
        assertTrue("Add rule" !in texts, "A rule that reads as dots can still be added: $texts")
    }

    @Test
    fun aMatchedOrderDoesNotNameThePayee() {
        val charge = RetailCharge("A", "2026-12-05", -4_200, emptyList())
        val order = RetailOrder("A", "Shop", "2026-12-05", listOf(charge), null, false, emptySet())
        val found = OrderTransaction("t1", "2026-12-05", -4_200, PAYEE, ACCOUNT, "", null, null, false)
        val match = OrderMatch(listOf(OrderCharge(order, charge)), OrderMatchKind.CONFIDENT, listOf(found))
        show { OrderMatchRows(state, listOf(match), null, null) }

        assertNoNames()
        assertShown("Matches $MASKED_NAME")
    }

    @Test
    fun anImportRowAndItsChoicesAreToldApartByDayAndRow() {
        val rows = listOf(StatementImportDraft("2026-12-05", -4_200, BANK_TEXT, null, "h1", rowNumber = 1))
        val review = reviewStatement(rows, listOf(ledger("a", PAYEE), ledger("b", OTHER_PAYEE)))
        val callbacks = StatementImportCallbacks({}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {})
        show { StatementReviewSection(review, mapOf(0 to StatementRowAction.Later), false, Long::toString, true, callbacks) }
        assertNoNames()

        assertShown("row 1")

        composeTestRule.onNodeWithText("row 1", substring = true).performClick()

        assertShown("Transactions in Actual")
        assertNoNames()
    }

    @Test
    fun unlinkingABankCountsTheAccountsTransactions() {
        val account = LinkedAccount("savings", ACCOUNT, "simpleFin", "p1", null, null, "2026-01-01")
        show { UnlinkBankDialog(account, session, "budget-1", {}, {}) }

        awaitText("0 transactions")
        assertNoNames()
    }

    @Test
    fun removingASharedPaymentSaysItsDay() {
        val bill = SharedBill("bill", CATEGORY, "shared", listOf(SharedBillMember("Maria", "maria", 60_000)), startMonth = "2026-01")
        show { RemovePaymentDialog(bill, TaggedPayment("t1", "2026-12-05", 4_200, "#shared"), false, {}, {}) }

        assertNoNames()
        assertShown(formatLiveDate("2026-12-05"))
    }

    @Test
    fun aRetirementCardDoesNotNameItsLinkedAccount() {
        val profiles = listOf(RetirementProfile(K401.id, accountIds = listOf("savings"), birthYear = 1985))
        val observing = CoroutineScope(Dispatchers.Default)
        with(session.planning) { observing.observe("budget-1") }
        runBlocking {
            session.planning.saveRetirementSetup("budget-1", listOf("US"), profiles, MaritalStatus.SINGLE)
            withTimeout(5_000) { while (session.planning.retirementProfiles != profiles) delay(10) }
        }
        val accounts = listOf(LiveAccountSummary("savings", ACCOUNT, 4_200, AccountKind.BANK, false))
        show { RetirementScreen(state, navigation, session, accounts) }

        assertShown("Linked to $MASKED_NAME")
        assertNoNames()
        runBlocking { observing.coroutineContext.job.cancelAndJoin() }
    }

    @Test
    fun aLoanPaymentCountsItsAccountsInsteadOfNamingThem() {
        session.accountRecords = listOf(named("account", "checking", SOURCE_ACCOUNT))
        val payment = LoanPayment(3_000, 1_200, 0)
        PendingLoanPayments.restore("budget-1", "hidden-loan", LoanPaymentAttempt("checking", payment))
        val loan = LiveAccountSummary("hidden-loan", ACCOUNT, -100_000, AccountKind.LOAN, false)
        show { LoanPaymentSheet(true, loan, payment, state, session) {} }

        awaitText("0 transactions")
        assertNoNames()
        assertShown("Paid from")
    }

    @Test
    fun aSuggestedSharedPaymentIsToldByItsDay() {
        val today = platformTodayIsoDate()
        val bill = SharedBill("bill", CATEGORY, "shared", listOf(SharedBillMember("Maria", "maria", 4_200)), startMonth = "2026-01")
        val money = TransactionItem(PAYEE, "", DAY, 4_200, "", recordId = "money-in", dateIso = today)
        show { SuggestedPayments(state, session, bill, listOf(money)) }

        assertShown(formatLiveDate(today))
        assertNoNames()
    }

    @Test
    fun linkingABankAccountDoesNotTitleItByName() {
        val bankAccount = BankProviderAccount("p1", ACCOUNT, null, "b1", null)
        show { LinkBankAccountDialog(SimpleFin to bankAccount, emptyList(), emptyList(), {}, {}, {}) }

        assertNoNames()
    }

    @Test
    fun aReportTableDoesNotNameItsRows() {
        val fallbacks = RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted")
        val own = mapOf(ReportSpecialRow.TRANSFERS to "Transfers")
        val names = ReportNames(RecordNames(emptyMap(), mapOf("bakery" to PAYEE), emptyMap(), fallbacks), emptyMap(), own)
        val report = CustomReport("c", "Spring", grouping = ReportGrouping.PAYEE)
        val rows = listOf(ReportRow("bakery", -4_200, 1), ReportRow(null, -100, 1, special = ReportSpecialRow.TRANSFERS))
        val result = CustomReportResult("2026-01-01", "2026-12-31", rows, -4_300, 2, emptyList(), emptyList(), emptyMap())
        show {
            ReportTable(state, report, result, names)
            ReportLegend(reportSeries(report, result, names))
        }

        assertNoNames()
        assertShown(MASKED_NAME)
        assertShown("Transfers")
    }

    @Test
    fun aSliceTappedWhileNamesAreHiddenKeepsItsRealNameInActivityAndTheSavedSearch() {
        val fallbacks = RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted")
        val names = ReportNames(RecordNames(emptyMap(), mapOf("bakery" to PAYEE), emptyMap(), fallbacks), emptyMap(), emptyMap())
        val report = CustomReport("c", "Spring", grouping = ReportGrouping.PAYEE)
        val rows = listOf(ReportRow("bakery", -4_200, 1))
        val result = CustomReportResult("2026-01-01", "2026-12-31", rows, -4_200, 1, emptyList(), emptyList(), emptyMap())
        val saveSearch = SaveActivitySearchState()
        show {
            val slice = reportSeries(report, result, names).single()
            LaunchedEffect(Unit) { openCustomReportActivity(state, navigation, CustomReportDrillSource(report, result, names), slice) }
            ActivitySavedSearchControls(state, session, rememberCoroutineScope(), "", saveSearch) {}
        }

        awaitText("Save search")
        assertNoNames()
        composeTestRule.onNodeWithText("Save search").performClick()
        composeTestRule.waitUntil(10_000) { saveSearch.showSaveSearchDialog }

        val stored = state.activitySearchFilters.map { runBlocking { it.label.load(maskNames = false) } }
        assertTrue(stored.any { PAYEE in it }, "Activity and the saved search would keep $stored")
        assertTrue(saveSearch.savedSearchNameDraft.isEmpty(), "The saved card would show ${saveSearch.savedSearchNameDraft}")
    }

    @Test
    fun aTagSliceKeepsItsTagHiddenInActivityAndInASavedSearchAppliedLater() {
        val fallbacks = RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted")
        val names = ReportNames(RecordNames(emptyMap(), emptyMap(), emptyMap(), fallbacks), emptyMap(), emptyMap())
        val report = CustomReport("c", "Spring", grouping = ReportGrouping.TAG)
        val rows = listOf(ReportRow("t", -4_200, 1, tags = listOf(TAG)))
        val result = CustomReportResult("2026-01-01", "2026-12-31", rows, -4_200, 1, emptyList(), emptyList(), emptyMap())
        show {
            val slice = reportSeries(report, result, names).single()
            LaunchedEffect(Unit) { openCustomReportActivity(state, navigation, CustomReportDrillSource(report, result, names), slice) }
            ActivitySearchFilterChips(state.activitySearchFilters) {}
        }

        awaitText("Tag:")
        assertNoNames()
        val saved = runBlocking { SavedActivitySearch("budget-1", "Trip", "", state.activitySearchFilters).toSavedSearch("s1") }
        val applied = saved.activityFilters().map { runBlocking { it.label.load(maskNames = true) } }
        assertTrue(applied.none { TAG in it }, "An applied saved search would read $applied")
    }

    @Test
    fun aChangeToNoCategorySaysSoInTheSyncCenter() {
        val edit = pendingTransactionWrite(status = "rejected").copy(patchJson = """{"category":"gone"}""")
        val work = SyncCenterWork(listOf(edit), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        show { SyncNeedsReviewSection(work, 1, state, session, navigation, listOf(transaction), null, emptyList()) }

        assertShown("Uncategorized")
        assertNoNames()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides true, content = content)
            }
        }
    }

    private fun assertNoNames() {
        composeTestRule.waitForIdle()
        val shown =
            composeTestRule.spokenTexts().filter { text ->
                listOf(PAYEE, OTHER_PAYEE, CATEGORY, ACCOUNT, BANK_TEXT, SOURCE_ACCOUNT, TAG).any {
                    it in
                        text
                }
            }
        assertTrue(shown.isEmpty(), "Names shown while hidden: $shown")
    }

    private fun assertShown(part: String) {
        val texts = composeTestRule.spokenTexts()
        assertTrue(texts.any { part in it }, "$part is missing from $texts")
    }

    private fun named(
        type: String,
        id: String,
        name: String,
    ) = record(type, id, name, """{"id":"$id","name":"$name"}""")

    private fun awaitText(part: String) =
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun putTransactions(vararg bodies: String) =
        runBlocking {
            bodies.forEachIndexed { index, body ->
                val row = record("transaction", "tx$index", json = body)
                database.budgetRecordDao().put(
                    row.copy(
                        budgetId = "budget-1",
                        localJson = body,
                        payeeId = "bakery",
                        recordDate = "2026-12-05",
                        amountMinor = -4_200,
                    ),
                )
            }
        }

    private fun ledger(
        id: String,
        payee: String,
    ) = StatementLedgerTransaction(
        id,
        "2026-12-05",
        -4_200,
        payee,
        null,
        null,
        null,
        cleared = false,
        reconciled = false,
        bankSynced = false,
        fileDate = null,
        fileAmountMinor = null,
        filePayee = null,
    )
}
