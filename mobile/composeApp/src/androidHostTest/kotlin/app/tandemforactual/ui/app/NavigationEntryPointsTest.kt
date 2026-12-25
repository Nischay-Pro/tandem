package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.shell.AppShellState
import app.tandemforactual.ui.app.shell.ShellNavigator
import app.tandemforactual.ui.app.shell.appNavigation
import app.tandemforactual.ui.app.shell.dropRequestsLeftBehind
import app.tandemforactual.ui.app.shell.openAccountsList
import app.tandemforactual.ui.app.shell.scanIntoAddForm
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetSheetRequest
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.pendingStatementItem
import app.tandemforactual.ui.feature.accounts.statementAccountTapped
import app.tandemforactual.ui.feature.budget.components.BudgetActionDock
import app.tandemforactual.ui.feature.transactions.components.ReceiptScanRequestEffect
import app.tandemforactual.ui.feature.transactions.components.TransactionReceiptScanButton
import app.tandemforactual.ui.feature.transactions.components.TransactionReceiptScanState
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanner
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_import_a_statement
import app.tandemforactual.ui.generated.resources.route_settings
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavigationEntryPointsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state =
        AppState().apply {
            selectedBudgetId = "budget"
            selectedBudget = "Family budget"
            interfaceMode = InterfaceMode.ADVANCED
        }

    @AfterTest
    fun stopReadingStatement() {
        QuickActionEvents.readingStatement = false
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun menuItems(
        opened: MutableList<AppRoute>,
        readOnly: Boolean = false,
        tracking: Boolean = false,
        openBudgetSheet: (BudgetSheetRequest) -> Unit = {},
        onImportStatement: () -> Unit,
    ) = appMenuItems(
        advanced = true,
        ruleCount = 0,
        scheduleCount = 0,
        payeeCount = 0,
        conflictCount = 0,
        reimbursementsOwedMinor = 0,
        formatMoney = { it.toString() },
        readOnly = readOnly,
        open = { opened += it },
        onAddTransaction = {},
        onScanReceipt = {},
        onManageBanks = {},
        onImportStatement = onImportStatement,
        onFeedback = {},
        tracking = tracking,
        openBudgetSheet = openBudgetSheet,
    )

    private fun showHeader(
        route: AppRoute,
        onBudget: () -> Unit = {},
    ) = show {
        AppHeader(
            route = route,
            state = state,
            showBack = false,
            onBack = {},
            onSync = {},
            syncStatus = MainCloudStatus.SYNCED,
            pendingWriteStatuses = emptyList(),
            onBudget = onBudget,
            onOpenRoute = {},
            actualConnected = true,
            liveAccounts = emptyList(),
            liveBudgetMonth = null,
            activitySelectionTotalMinor = null,
            conflictTitle = null,
        )
    }

    @Test
    fun theMenuTopBarOpensSettings() {
        var settings = 0
        show {
            AppMenu(
                visible = true,
                state = state,
                syncStatus = MainCloudStatus.SYNCED,
                syncCaption = null,
                syncUpdateAvailable = false,
                items = emptyList(),
                onClose = {},
                onBudgetSettings = { settings++ },
                onSwitchBudget = {},
                onSyncCenter = {},
                onAbout = {},
                onLicenses = {},
            )
        }

        composeTestRule.onNodeWithText("Settings").performClick()
        assertEquals(1, settings)
    }

    @Test
    fun theMenuFindsSettingsAndAsksWhichAccountToImportInto() {
        val opened = mutableListOf<AppRoute>()
        var imports = 0
        val items = menuItems(opened) { imports++ }

        items.single { it.id == Res.string.route_settings.key }.onClick()
        items.single { it.id == Res.string.menu_import_a_statement.key }.onClick()

        assertEquals(listOf(AppRoute.SETTINGS), opened)
        assertEquals(1, imports)
    }

    @Test
    fun accountsAsksWhichAccountAStatementGoesInto() {
        state.choosingStatementAccount = true
        show { LazyColumn { pendingStatementItem(state) } }

        composeTestRule.onNodeWithText("Pick an account to import into").assertExists()
    }

    @Test
    fun aDroppedStatementNamesItsFileInsteadOfTheGeneralPrompt() {
        state.choosingStatementAccount = true
        state.pendingStatementFile = PickedStatementFile("statement.csv", "")
        show { LazyColumn { pendingStatementItem(state) } }

        composeTestRule.onNodeWithText("Choose the account to import statement.csv into.").assertExists()
    }

    @Test
    fun aStatementStillBeingReadSaysSoUntilItArrives() {
        state.pendingStatementFile = PickedStatementFile("statement.csv", "")
        QuickActionEvents.readingStatement = true
        show { LazyColumn { pendingStatementItem(state) } }

        composeTestRule.onNodeWithText("Reading statement…").assertExists()
        composeTestRule.onNodeWithText("Choose the account to import statement.csv into.").assertDoesNotExist()

        QuickActionEvents.readingStatement = false
        composeTestRule.onNodeWithText("Choose the account to import statement.csv into.").assertExists()
        composeTestRule.onNodeWithText("Reading statement…").assertDoesNotExist()
    }

    @Test
    fun theScanButtonIsLabelledAndOffersCameraOrLibrary() {
        val scan = TransactionReceiptScanState()
        scan.receiptScanner = ReceiptScanner(canTakePhoto = true, takePhoto = {}, choosePhoto = {})
        show { TransactionReceiptScanButton(scan) {} }

        composeTestRule.onNodeWithText("Scan receipt").performClick()
        composeTestRule.onNodeWithText("Take a photo").assertExists()
    }

    @Test
    fun homeShowsTheBudgetNameAndOpensTheBudgetPicker() {
        var picker = 0
        showHeader(AppRoute.HOME) { picker++ }

        composeTestRule.onNodeWithText("Family budget").performClick()
        assertEquals(1, picker)
        composeTestRule.onNodeWithContentDescription("Advanced mode, with more tabs, tools and detail").assertExists()
    }

    @Test
    fun aTabTitleThatIsNotTheBudgetDoesNotSwitchBudgets() {
        showHeader(AppRoute.REPORTS)

        composeTestRule.onNodeWithText("Reports").assertIsNotEnabled()
    }

    @Test
    fun theAddGroupButtonIsLabelledWhenThereIsRoom() {
        showDock(480.dp)

        composeTestRule.onNodeWithText("Add group").assertExists()
        composeTestRule.onNodeWithContentDescription("Add category group").assertExists()
    }

    @Test
    fun aNarrowBudgetKeepsAddGroupToItsIconAndDescription() {
        showDock(280.dp)

        composeTestRule.onNodeWithText("Add group").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Add category group").assertExists()
        composeTestRule.onNodeWithText("Add transaction").assertExists()
    }

    private fun showDock(width: Dp) =
        show {
            BudgetActionDock(
                visible = true,
                readOnlyMode = false,
                showTransactionAction = true,
                actionsCompact = false,
                onAddGroup = {},
                onNewTransaction = {},
                modifier = Modifier.requiredWidth(width),
            )
        }

    @Test
    fun accountsAndReportsHaveTheirOwnTabIcons() {
        assertEquals(Lucide.Landmark, lucideGlyph(AppRoute.ACCOUNTS))
        assertEquals(Lucide.ChartPie, lucideGlyph(AppRoute.REPORTS))
        assertNull(lucideGlyph(AppRoute.BUDGET))
    }

    @Test
    fun readOnlyBudgetsHideImportAStatement() {
        val items = menuItems(mutableListOf(), readOnly = true) {}

        assertFalse(items.any { it.id == Res.string.menu_import_a_statement.key })
    }

    @Test
    fun aTappedAccountGetsTheFilePickerOnlyWhenAsked() {
        state.statementAccountTapped("checking")
        assertNull(state.statementPickAccountId)

        state.choosingStatementAccount = true
        state.statementAccountTapped("checking")

        assertEquals("checking", state.statementPickAccountId)
        assertFalse(state.choosingStatementAccount)
    }

    @Test
    fun aDroppedFileWinsOverTheFilePicker() {
        state.choosingStatementAccount = true
        state.statementPickAccountId = "savings"

        state.offerStatementFile(PickedStatementFile("statement.csv", ""))
        state.statementAccountTapped("checking")

        assertFalse(state.choosingStatementAccount)
        assertNull(state.statementPickAccountId)
    }

    @Test
    fun closingTheBudgetForgetsTheAccountChoice() {
        state.choosingStatementAccount = true
        state.statementPickAccountId = "checking"

        state.clearBudgetSession()

        assertFalse(state.choosingStatementAccount)
        assertNull(state.statementPickAccountId)
    }

    @Test
    fun importOpensTheAccountsListNotAnAccountLeftOpen() {
        val calls = mutableListOf<String>()
        val navigation =
            AppNavigation(
                open = { calls += "open $it" },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = { calls += "tab $it" },
                back = {},
                backToList = {},
                selectTabRoot = { calls += "root $it" },
            )

        navigation.openAccountsList(InterfaceMode.ADVANCED, AppRoute.ACCOUNT_DETAIL)
        navigation.openAccountsList(InterfaceMode.MINIMAL, AppRoute.HOME)
        navigation.openAccountsList(InterfaceMode.ADVANCED, AppRoute.ACCOUNTS)

        assertEquals(listOf("root ACCOUNTS", "open ACCOUNTS"), calls)
    }

    @Test
    fun requestsAreDroppedOnceTheirScreenIsLeft() {
        state.receiptScanRequested = true
        state.dropRequestsLeftBehind(AppRoute.NEW_TRANSACTION)
        assertTrue(state.receiptScanRequested)

        state.choosingStatementAccount = true
        state.dropRequestsLeftBehind(AppRoute.ACCOUNTS)
        assertTrue(state.choosingStatementAccount)
        assertFalse(state.receiptScanRequested)

        state.statementPickAccountId = "checking"
        state.dropRequestsLeftBehind(AppRoute.ACCOUNT_DETAIL)
        assertFalse(state.choosingStatementAccount)
        assertEquals("checking", state.statementPickAccountId)

        state.dropRequestsLeftBehind(AppRoute.HOME)
        assertNull(state.statementPickAccountId)
    }

    @Test
    fun importFromTheMenuKeepsTheAccountsListAndItsPrompt() {
        val shell =
            AppShellState(
                mutableStateListOf(AppRouteEntry(AppRoute.HOME, 1), AppRouteEntry(AppRoute.ACCOUNTS, 2)),
                mutableStateOf(3L),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        val navigation = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true).appNavigation()
        var listShown by mutableStateOf(true)
        show { if (listShown) LazyColumn { pendingStatementItem(state) } }

        state.choosingStatementAccount = true
        navigation.openAccountsList(InterfaceMode.ADVANCED, shell.backStack.last().route)
        state.dropRequestsLeftBehind(shell.backStack.last().route)
        listShown = false
        composeTestRule.waitForIdle()
        listShown = true

        assertEquals(listOf(1L, 2L), shell.backStack.map { it.id })
        composeTestRule.onNodeWithText("Pick an account to import into").assertExists()
    }

    @Test
    fun importFromAnOpenAccountGoesBackToTheList() {
        val shell =
            AppShellState(
                mutableStateListOf(
                    AppRouteEntry(AppRoute.HOME, 1),
                    AppRouteEntry(AppRoute.ACCOUNTS, 2),
                    AppRouteEntry(AppRoute.ACCOUNT_DETAIL, 3),
                ),
                mutableStateOf(4L),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        val navigation = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true).appNavigation()

        state.choosingStatementAccount = true
        navigation.openAccountsList(InterfaceMode.ADVANCED, shell.backStack.last().route)
        state.dropRequestsLeftBehind(shell.backStack.last().route)

        assertEquals(listOf(AppRoute.HOME, AppRoute.ACCOUNTS), shell.backStack.map { it.route })
        assertTrue(state.choosingStatementAccount)
    }

    @Test
    fun onlyTheAddFormOnTopOpensARequestedScan() {
        val opened = mutableListOf<String>()
        show {
            Column {
                ReceiptScanRequestEffect(state, isForeground = false) { opened += "underneath" }
                ReceiptScanRequestEffect(state, isForeground = true) { opened += "on top" }
            }
        }

        composeTestRule.runOnIdle { state.receiptScanRequested = true }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(1_000)

        composeTestRule.runOnIdle {
            assertEquals(listOf("on top"), opened)
            assertFalse(state.receiptScanRequested)
        }
    }

    @Test
    fun aScanWhileTheAddFormIsOpenUsesThatForm() {
        var forms = 0
        val navigation =
            AppNavigation(
                open = {},
                reset = {},
                replaceTop = {},
                newTransaction = { forms++ },
                selectTab = {},
                back = {},
                backToList = {},
            )

        navigation.scanIntoAddForm(state, AppRoute.NEW_TRANSACTION)
        assertEquals(0, forms)
        assertTrue(state.receiptScanRequested)

        navigation.scanIntoAddForm(state, AppRoute.HOME)
        assertEquals(1, forms)
    }

    @Test
    fun findAFeatureTurnsUpTheBudgetTabsTools() {
        val requests = mutableListOf<BudgetSheetRequest>()
        val items = menuItems(mutableListOf(), openBudgetSheet = { requests += it }) {}
        show {
            var query by remember { mutableStateOf("") }
            Column { MenuFeatures(state, items, query) { query = it } }
        }

        listOf("template", "apply", "overwrite").forEach { query ->
            composeTestRule.onNode(hasSetTextAction()).performTextReplacement(query)
            composeTestRule.onNodeWithText("Plan templates").assertExists()
        }
        composeTestRule.onNodeWithText("Plan templates").performClick()
        assertEquals(listOf(BudgetSheetRequest.TEMPLATES), requests)

        fun tools(
            readOnly: Boolean = false,
            tracking: Boolean = false,
        ) = menuItems(mutableListOf(), readOnly, tracking) {}.map { it.id }.filter { it in BUDGET_TOOLS }
        assertEquals(BUDGET_TOOLS, tools())
        assertEquals(BUDGET_TOOLS.take(2), tools(tracking = true))
        assertEquals(emptyList(), tools(readOnly = true))
    }

    private companion object {
        val BUDGET_TOOLS = listOf("budget_plan_templates", "budget_copy_last_month", "budget_auto_assign", "budget_hold_next_month")
    }
}
