package app.tandemforactual.ui.app

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.app.shell.dropRequestsLeftBehind
import app.tandemforactual.ui.app.shell.openAccountsList
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.ForgetStatementAccountChoice
import app.tandemforactual.ui.feature.accounts.pendingStatementItem
import app.tandemforactual.ui.feature.accounts.statementAccountTapped
import app.tandemforactual.ui.feature.budget.components.BudgetActionDock
import app.tandemforactual.ui.feature.transactions.components.TransactionReceiptScanButton
import app.tandemforactual.ui.feature.transactions.components.TransactionReceiptScanState
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanner
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_import_a_statement
import app.tandemforactual.ui.generated.resources.route_settings
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun menuItems(
        opened: MutableList<AppRoute>,
        readOnly: Boolean = false,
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
    fun theAddGroupButtonIsLabelled() {
        show {
            BudgetActionDock(
                visible = true,
                readOnlyMode = false,
                showTransactionAction = true,
                actionsCompact = false,
                onAddGroup = {},
                onNewTransaction = {},
            )
        }

        composeTestRule.onNodeWithText("Add group").assertExists()
        composeTestRule.onNodeWithContentDescription("Add category group").assertExists()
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
    fun leavingAccountsForgetsTheAccountChoice() {
        var onAccounts by mutableStateOf(true)
        show { if (onAccounts) ForgetStatementAccountChoice(state) }
        state.choosingStatementAccount = true

        onAccounts = false
        composeTestRule.waitForIdle()

        assertFalse(state.choosingStatementAccount)
    }

    @Test
    fun switchingBudgetForgetsTheAccountChoice() {
        show { ForgetStatementAccountChoice(state) }
        state.choosingStatementAccount = true

        state.selectedBudgetId = "other"
        composeTestRule.waitForIdle()
        assertFalse(state.choosingStatementAccount)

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

        navigation.openAccountsList(InterfaceMode.ADVANCED)
        navigation.openAccountsList(InterfaceMode.MINIMAL)

        assertEquals(listOf("root ACCOUNTS", "open ACCOUNTS"), calls)
    }

    @Test
    fun requestsAreDroppedOnceTheirScreenIsLeft() {
        state.choosingStatementAccount = true
        state.receiptScanRequested = true

        state.dropRequestsLeftBehind(AppRoute.NEW_TRANSACTION)
        assertTrue(state.receiptScanRequested)
        state.dropRequestsLeftBehind(AppRoute.ACCOUNTS)
        assertTrue(state.choosingStatementAccount)
        assertFalse(state.receiptScanRequested)

        state.dropRequestsLeftBehind(AppRoute.ACCOUNT_DETAIL)
        assertFalse(state.choosingStatementAccount)
    }
}
