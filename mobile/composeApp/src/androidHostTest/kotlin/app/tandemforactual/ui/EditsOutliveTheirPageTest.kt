package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.importing.StatementDateOrder
import app.tandemforactual.ui.core.importing.parseStatementImport
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryAmount
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.isBusyForSignOut
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountBalanceUpdate
import app.tandemforactual.ui.feature.accounts.AccountReconcileFlow
import app.tandemforactual.ui.feature.accounts.AccountReconcileState
import app.tandemforactual.ui.feature.accounts.AddAccountSheet
import app.tandemforactual.ui.feature.accounts.AddAccountSheetState
import app.tandemforactual.ui.feature.accounts.CloseAccountDialog
import app.tandemforactual.ui.feature.accounts.StatementImportFlow
import app.tandemforactual.ui.feature.accounts.rememberAccountActivityState
import app.tandemforactual.ui.feature.accounts.rememberStatementImportState
import app.tandemforactual.ui.feature.budget.components.AssignedAmountSheet
import app.tandemforactual.ui.feature.budget.components.MoveMoneySheet
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import app.tandemforactual.ui.feature.rules.ApplyRuleOffer
import app.tandemforactual.ui.feature.rules.ApplyRuleOfferDialog
import app.tandemforactual.ui.feature.rules.PayeeCleanupStep
import app.tandemforactual.ui.feature.rules.runPayeeCleanupSteps
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_cleanup_stopped
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BUDGET = "budget-1"

/** A change to the budget that is still waiting for the database is made though its page or sheet was left. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class EditsOutliveTheirPageTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val server = SplitDeleteFlowTest.PlainActualServer().apply { down = true }
    private val session =
        databases.track(
            TandemMobileSession(
                TandemApiClient(http = server.http),
                database,
                { 1_000L },
                memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                currentDateIso = { "2026-12-30" },
            ),
        )
    private val repository = LocalBudgetRepository(database) { 1_000L }
    private val checking = LiveAccountSummary("checking", "Checking", 124_000L, AccountKind.OTHER, false)
    private val release = CompletableDeferred<Unit>()
    private var here by mutableStateOf(true)
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            selectedMonthId = "2026-12"
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        }

    @Test
    fun anAccountAddedJustBeforeLeavingIsAdded() {
        val sheet =
            AddAccountSheetState(
                visible = mutableStateOf(true),
                name = mutableStateOf("Joint checking"),
                offBudget = mutableStateOf(false),
                groupId = mutableStateOf(""),
                kindKey = mutableStateOf("checking"),
                balance = mutableStateOf(""),
            )
        show { AddAccountSheet(sheet, state, session) }
        composeTestRule.waitForIdle()
        holdTheDatabase()

        composeTestRule.onAllNodes(hasText("Add account") and hasClickAction()).onFirst().performClick()
        leaveAndLetTheSaveGoOn()

        composeTestRule.waitUntil(5_000) { queued() == listOf(BudgetReorderKind.CREATE_ACCOUNT) }
    }

    @Test
    fun anAmountAssignedJustBeforeLeavingIsSavedAndCanBeUndone() {
        val groceries = LiveCategorySummary("food", "Groceries", 40_000L, -12_000L, 28_000L)
        show {
            val sheets = rememberCategoryDetailSheetState(BUDGET, "food", "2026-12", "everyday")
            sheets.assignedAmountDraft = "450.00"
            AssignedAmountSheet(true, state, session, groceries, sheets, rememberCoroutineScope())
        }
        composeTestRule.waitForIdle()
        holdTheDatabase()

        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { session.budgetQueue.isPersistingBudgetMutation }
        assertTrue(session.isBusyForSignOut)
        leaveAndLetTheSaveGoOn()

        composeTestRule.waitUntil(5_000) { queued() == listOf(BudgetReorderKind.SET_CATEGORY_AMOUNT) }
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.undo != null }
    }

    @Test
    fun aCleanupThatStopsAfterLeavingSaysHowFarItGot() {
        holdTheDatabase()
        val page = databases.scope()
        val steps = listOf(PayeeCleanupStep.Rename("corner-shop", "Corner Shop"), PayeeCleanupStep.Rename("cafe", " "))
        runPayeeCleanupSteps(steps, state, session, page)
        composeTestRule.waitUntil(5_000) { session.budgetQueue.isPersistingBudgetMutation }
        page.cancel()

        release.complete(Unit)

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(pluralUiText(Res.plurals.rules_cleanup_stopped, 2, "1", "2"), session.transactions.undoNotice?.message)
        assertEquals(listOf(BudgetReorderKind.RENAME_PAYEE), queued())
    }

    @Test
    fun anEditIsNotWrittenToStorageOpenedAfterItWasAskedFor() {
        val other = databases.open()
        holdTheDatabase()
        val page = databases.scope()
        page.launch {
            session.finishing(BUDGET) { budget -> session.budgetEdits.setBudgetCategoryAmount(budget, "food", "2026-12", 45_000L, null) }
        }
        composeTestRule.waitUntil(5_000) { session.budgetQueue.isPersistingBudgetMutation }
        page.coroutineContext[Job]?.cancel()
        // The other storage is bound at once, but reading from it waits for the save this one still holds.
        databases.scope().launch { session.bindEncryptedBudgetDatabase("budget-2", other) }
        composeTestRule.waitUntil(5_000) { session.boundEncryptedBudgetId == "budget-2" }

        release.complete(Unit)

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(uiText(Res.string.session_change_save_failed), session.transactions.undoNotice?.message)
        runBlocking {
            assertEquals(emptyList(), LocalBudgetRepository(other) { 1_000L }.readBudgetMutationQueue().items)
            assertEquals(emptyList(), LocalBudgetRepository(database) { 1_000L }.readBudgetMutationQueue().items)
        }
    }

    @Test
    fun moneyMovedJustBeforeLeavingIsMovedAndCanBeUndone() {
        moveMoneyThenLeave()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.undo != null }
        assertEquals(listOf(BUDGET), queuedBudgets())
    }

    @Test
    fun moneyIsMovedInTheBudgetItWasAskedInThoughAnotherIsOpened() {
        moveMoneyThenLeave(switchBudget = true)

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        assertEquals(listOf(BUDGET), queuedBudgets())
    }

    @Test
    fun aBalanceUpdatedJustBeforeLeavingIsAdjustedOnce() {
        signIn()
        val visible = mutableStateOf(true)
        show { AccountBalanceUpdate(visible, state, session, checking) }
        composeTestRule.pressNumber("New balance", "5")

        leaveWhileHeld { composeTestRule.onNodeWithText("Save").performClick() }

        waitForTheTransactionSave()
        assertEquals(listOf("CREATE"), pending().map { it.action })
    }

    @Test
    fun anAccountClosedJustBeforeLeavingIsClosed() {
        signIn()
        val wallet = LiveAccountSummary("wallet", "Wallet", 0L, AccountKind.OTHER, false)
        show {
            CloseAccountDialog(wallet, listOf(wallet, checking), "", {}, "", {}, {}, state, session, noNavigation, rememberCoroutineScope())
        }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Close account") and isEnabled() and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }

        leaveWhileHeld { composeTestRule.onNode(hasText("Close account") and hasClickAction()).performClick() }

        composeTestRule.waitUntil(5_000) { queued() == listOf(BudgetReorderKind.CLOSE_ACCOUNT) }
    }

    @Test
    fun aReconciliationConfirmedJustBeforeLeavingLocksItsTransactions() {
        signIn()
        val reconcile = AccountReconcileState(mutableStateOf(true), mutableStateOf(emptyMap()), mutableStateOf("-10.00"))
        show {
            val activity = rememberAccountActivityState(state, session, checking)
            activity.clearedBalanceMinor = -1_000L
            val cleared = TransactionItem("Corner Market", "Groceries", "Dec 28", -1_000, "C", recordId = "txn-1", cleared = true)
            AccountReconcileFlow(reconcile, activity, state, session, checking, listOf(cleared), rememberCoroutineScope())
        }
        composeTestRule.waitForIdle()

        leaveWhileHeld { composeTestRule.onNodeWithText("Mark reconciled").performClick() }

        waitForTheTransactionSave()
        assertEquals(listOf("txn-1" to "UPDATE"), pending().map { it.recordId to it.action })
    }

    @Test
    fun aStatementImportedJustBeforeLeavingIsImported() {
        importStatementThenLeave()

        composeTestRule.waitUntil(5_000) { queued() == listOf(BudgetReorderKind.IMPORT_STATEMENT) }
    }

    @Test
    fun aStatementIsImportedIntoItsBudgetThoughAnotherIsOpened() {
        importStatementThenLeave(switchBudget = true)

        composeTestRule.waitUntil(5_000) { queued() == listOf(BudgetReorderKind.IMPORT_STATEMENT) }
        assertEquals(listOf(BUDGET), queuedBudgets())
    }

    @Test
    fun aRuleAppliedJustBeforeLeavingChangesWhatItMatches() {
        signIn()
        val offer = ApplyRuleOffer { listOf("txn-1") }
        val rule = """{"conditions":[],"actions":[{"op":"set","field":"cleared","value":false}]}"""
        runBlocking { offer.offer(Json.parseToJsonElement(rule).jsonObject) {} }
        show { ApplyRuleOfferDialog(offer, state, session) }

        leaveWhileHeld { composeTestRule.onNodeWithText("Apply to 1 transaction").performClick() }

        // The undo offer is the last thing the batch does.
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice?.undo != null }
        assertEquals(listOf("txn-1" to "UPDATE"), pending().map { it.recordId to it.action })
    }

    /** Until the save has ended, not only written, as tearing the test down can't end it on the blocked main thread. */
    private fun waitForTheTransactionSave() {
        composeTestRule.waitUntil(5_000) { pending().isNotEmpty() && !session.isSavingTransaction }
    }

    private fun moveMoneyThenLeave(switchBudget: Boolean = false) {
        signIn()
        val food = LiveCategorySummary("food", "Groceries", 40_000L, -12_000L, 28_000L)
        val dining = LiveCategorySummary("dining", "Dining out", 10_000L, -9_000L, 1_000L)
        show {
            val sheets = rememberCategoryDetailSheetState(BUDGET, "food", "2026-12", "everyday")
            sheets.moveMoneyFromId = "food"
            sheets.moveMoneyToId = "dining"
            sheets.moveMoneyAmountDraft = "25.00"
            val categories = listOf("Everyday" to food, "Everyday" to dining)
            MoveMoneySheet(true, state, session, food, sheets, categories, null, rememberCoroutineScope())
        }
        composeTestRule.waitForIdle()

        leaveWhileHeld(switchBudget) { composeTestRule.onNode(hasText("Move money") and hasClickAction()).performClick() }
    }

    private fun importStatementThenLeave(switchBudget: Boolean = false) {
        signIn()
        val contents = listOf("!Type:Bank", "D12/14/2026", "T-42.50", "PWhole Foods", "^").joinToString("\n")
        show {
            val import = rememberStatementImportState(state, checking)
            LaunchedEffect(Unit) {
                import.pickedFile = PickedStatementFile("checking-december.qif", contents)
                import.parseResult =
                    parseStatementImport("checking-december.qif", contents, StatementDateOrder.MONTH_DAY_YEAR, 2, "comma-dot", null)
                import.ledger = emptyList()
                import.showDialog = true
            }
            StatementImportFlow(import, state, session, checking, rememberCoroutineScope())
        }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Apply 1 change") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }

        leaveWhileHeld(switchBudget) { composeTestRule.onNode(hasText("Apply 1 change") and hasClickAction()).performClick() }
    }

    /** A signed-in budget on this device whose server can't be reached, so every change stays in the queue. */
    private fun signIn() {
        runBlocking {
            session.restoreStoredSession()
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Checking"}"""),
                        cachedRecord("account", "wallet", "r2", """{"id":"wallet","name":"Wallet"}"""),
                        cachedRecord(
                            "transaction",
                            "txn-1",
                            "r3",
                            """{"id":"txn-1","amount":-1000,"account":"checking","date":"2026-12-28","cleared":true}""",
                        ).copy(accountId = "checking", amountMinor = -1_000L, recordDate = "2026-12-28"),
                    ),
            )
            session.loadLocalRecords(BUDGET)
        }
    }

    private fun pending() = runBlocking { repository.readPendingWrites(BUDGET) }

    private fun queuedBudgets(): List<String> =
        session.budgetQueue.budgetReorderQueue.moves
            .map { it.budgetId }

    /** [act] asks for a save while the database is taken; the page is then left, and only after that can it be written. */
    private fun leaveWhileHeld(
        switchBudget: Boolean = false,
        act: () -> Unit,
    ) {
        holdTheDatabase()
        act()
        composeTestRule.waitForIdle()
        if (switchBudget) composeTestRule.runOnIdle { state.selectedBudgetId = "budget-2" }
        leaveAndLetTheSaveGoOn()
    }

    private val noNavigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun queued(): List<BudgetReorderKind> =
        session.budgetQueue.budgetReorderQueue.moves
            .map { it.kind }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) content()
            }
        }
    }

    /** Takes the only connection, as a long sync does, so the next save has to wait. */
    private fun holdTheDatabase() {
        val held = CompletableDeferred<Unit>()
        databases.scope().launch {
            database.useWriterConnection { connection ->
                connection.immediateTransaction {
                    held.complete(Unit)
                    release.await()
                }
            }
        }
        runBlocking { held.await() }
    }

    private fun leaveAndLetTheSaveGoOn() {
        composeTestRule.waitForIdle()
        here = false
        composeTestRule.waitForIdle()
        release.complete(Unit)
    }
}
