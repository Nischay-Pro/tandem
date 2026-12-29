@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.ui.app.AppMenu
import app.tandemforactual.ui.app.appMenuItems
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.LINKED_BANKS_ACCOUNTS_ACTION
import app.tandemforactual.ui.core.PROJECT_URL
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.platformAppVersionName
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.serverUpdateNotices
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionConflicts
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shell_sample_caption
import org.jetbrains.compose.resources.stringResource

/** The full-screen app menu with its counts, shortcuts and budget links. */
@Composable
internal fun ShellMenu(chrome: ShellChromeState) {
    val ctx = chrome.ctx
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val openFromMenu: (AppRoute) -> Unit = ctx::openFromMenu
    val hiddenItems = hiddenBudgetMenuItems(state, ctx.navigation, mobileSession)
    AppMenu(
        visible = state.menuOpen && state.selectedBudgetId.isNotBlank(),
        state = state,
        syncStatus = chrome.mainCloudStatus,
        syncCaption = chrome.syncCaption(stringResource(Res.string.shell_sample_caption), syncMomentFormatTemplates())?.resolve(),
        syncUpdateAvailable = serverUpdateNotices(mobileSession.serverVersions, platformAppVersionName()).isNotEmpty(),
        items =
            hiddenItems +
                appMenuItems(
                    advanced = state.interfaceMode == InterfaceMode.ADVANCED,
                    ruleCount = mobileSession.ruleRecords.size,
                    scheduleCount = ctx.shell.liveSchedules.size,
                    payeeCount = rememberPayeeCount(mobileSession),
                    conflictCount = mobileSession.pendingWrites.transactionConflicts().size,
                    reimbursementsOwedMinor = mobileSession.reimbursementsOwedMinor(),
                    formatMoney = state::maskedCurrency,
                    readOnly = state.readOnlyMode,
                    open = openFromMenu,
                    onAddTransaction = {
                        state.menuOpen = false
                        ctx.navigation.newTransaction(null)
                    },
                    onScanReceipt = {
                        state.menuOpen = false
                        state.receiptScanRequested = true
                        ctx.navigation.newTransaction(null)
                    },
                    onManageBanks = {
                        state.accountsRequestedAction = LINKED_BANKS_ACCOUNTS_ACTION
                        openFromMenu(AppRoute.ACCOUNTS)
                    },
                    onImportStatement = {
                        state.menuOpen = false
                        state.choosingStatementAccount = true
                        ctx.navigation.openAccountsList(state.interfaceMode, ctx.route)
                    },
                    onFeedback = { ctx.uriHandler.openUri("$PROJECT_URL/issues") },
                    tracking = state.isTrackingBudget,
                    openBudgetSheet = ctx::openBudgetSheet,
                    yearReview = !mobileSession.planning.yearReviewOff(state.selectedBudgetId),
                ),
        onClose = { state.menuOpen = false },
        onBudgetSettings = { openFromMenu(AppRoute.SETTINGS) },
        onSwitchBudget = {
            state.menuOpen = false
            ctx.navigation.open(AppRoute.SWITCH_BUDGET)
        },
        onSyncCenter = { openFromMenu(AppRoute.SYNC_CENTER) },
        onAbout = { openFromMenu(AppRoute.ABOUT) },
        onLicenses = { openFromMenu(AppRoute.MERCHANT_ICON_LICENSES) },
    )
}

private fun TandemMobileSession.reimbursementsOwedMinor(): Long =
    planning.reimbursements
        .filterNot { it.received }
        .sumOf { it.amountMinor }

/** The Accounts list itself, not an account left open on its tab; a list already on screen stays as it is. */
internal fun AppNavigation.openAccountsList(
    mode: InterfaceMode,
    current: AppRoute,
) {
    if (current == AppRoute.ACCOUNTS) return
    if (AppRoute.ACCOUNTS in navigationRoutes(mode)) selectTabRoot(AppRoute.ACCOUNTS) else open(AppRoute.ACCOUNTS)
}

private fun ShellContext.openFromMenu(target: AppRoute) {
    state.menuOpen = false
    if (target in navigationRoutes(state.interfaceMode)) {
        navigation.selectTab(target)
    } else {
        navigation.open(target)
    }
}

/** Requests meant for one screen: a receipt scan for the add form, and the statement import's account choice. */
internal fun AppState.dropRequestsLeftBehind(route: AppRoute) {
    if (!route.isTransactionForm()) receiptScanRequested = false
    if (route != AppRoute.ACCOUNTS) choosingStatementAccount = false
    if (route != AppRoute.ACCOUNTS && route != AppRoute.ACCOUNT_DETAIL) statementPickAccountId = null
}

/** How many payees there are, without the ones that stand for accounts. */
@Composable
private fun rememberPayeeCount(mobileSession: TandemMobileSession): Int {
    val payees = mobileSession.payeeRecords
    return remember(payees) { payees.count { it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) == null } }
}
