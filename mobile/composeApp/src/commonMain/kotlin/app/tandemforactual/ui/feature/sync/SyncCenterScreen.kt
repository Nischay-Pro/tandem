@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformBuildVersionName
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.BudgetSyncOverview
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetSyncOverview
import app.tandemforactual.ui.core.session.downloadAgainBlocker
import app.tandemforactual.ui.core.session.downloadBudgetAgain
import app.tandemforactual.ui.core.session.retryFailedWork
import app.tandemforactual.ui.core.session.serverUpdateNotices
import app.tandemforactual.ui.core.session.unsentChangeCount
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_center_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_center_update_app_detail
import app.tandemforactual.ui.generated.resources.sync_center_update_app_title
import app.tandemforactual.ui.generated.resources.sync_center_update_server_detail
import app.tandemforactual.ui.generated.resources.sync_center_update_server_title
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_download_again_confirm
import app.tandemforactual.ui.generated.resources.sync_download_again_dismiss
import app.tandemforactual.ui.generated.resources.sync_download_again_lead
import app.tandemforactual.ui.generated.resources.sync_download_again_nothing_unsent
import app.tandemforactual.ui.generated.resources.sync_download_again_title
import app.tandemforactual.ui.generated.resources.sync_download_again_unsent
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SyncCenterScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    liveSchedules: List<LiveScheduleSummary>,
    onSyncNow: () -> Unit,
) {
    if (state.selectedBudgetId.isBlank()) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.sync_choose_budget_title),
                stringResource(Res.string.sync_center_choose_budget_detail),
                actionLabel = stringResource(Res.string.sync_choose_budget_action),
                onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
            )
        }
        return
    }
    val work = syncCenterWork(state, mobileSession)
    val scope = rememberCoroutineScope()
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    val retryable =
        work.transactionsNeedingReview.count { it.status == "uncertain" } + bankLinks.count { it.failure != null } +
            (if (mobileSession.planning.syncStatus.retryable) 1 else 0)
    val conflictCount = work.transactionsNeedingReview.count { it.status == "conflict" }
    var retrying by remember { mutableStateOf(false) }
    var confirmingDownload by remember { mutableStateOf(false) }
    val budgetOverview by rememberBudgetSyncOverview(state, mobileSession)
    val versionNotices = serverUpdateNotices(mobileSession.serverVersions, platformBuildVersionName())
    SyncCenterLinkedAccountsEffect(state, mobileSession)
    PageLazyColumn {
        serverUpdateNoticeItems(mobileSession)
        serverVersionNoticeItems(versionNotices)
        item(key = "sync-center-overview") {
            SyncCenterOverview(state, mobileSession, navigation, work, onSyncNow) { confirmingDownload = true }
        }
        item(key = "sync-center-receipt-storage") { ReceiptPhotoStorageBanner(state.selectedBudgetId, mobileSession, navigation) }
        if (work.attentionCount > 0) {
            item(key = "sync-center-review-section") {
                SyncNeedsReviewSection(
                    work,
                    work.attentionCount,
                    state,
                    mobileSession,
                    navigation,
                    liveTransactions,
                    liveBudgetMonth,
                    liveSchedules,
                )
            }
        }
        if (retryable > 0 || conflictCount > 0) {
            item(key = "sync-center-actions") {
                SyncCenterActions(
                    retryableCount = retryable,
                    conflictCount = conflictCount,
                    busy = retrying || mobileSession.isSyncing,
                    onRetry = {
                        retrying = true
                        scope.launch { retryFailedSyncWork(state, mobileSession) { retrying = false } }
                    },
                    onResolve = { navigation.open(AppRoute.CONFLICT_INBOX) },
                )
            }
        }
        syncCenterDetailItems(budgetOverview, bankLinks, mobileSession, navigation, state) { confirmingDownload = true }
    }
    if (confirmingDownload) DownloadAgainConfirmation(state, mobileSession, navigation, scope) { confirmingDownload = false }
}

@Composable
private fun DownloadAgainConfirmation(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    val vault = LocalEncryptedBudgetVault.current
    val password = state.encryptedPassword
    DownloadAgainDialog(mobileSession, state.selectedBudgetId, password, onDismiss = onDismiss) {
        onDismiss()
        scope.launch {
            if (mobileSession.downloadBudgetAgain(state.selectedBudgetId, vault, password) != null) {
                navigation.reset(AppRoute.SWITCH_BUDGET)
            }
        }
    }
}

/** Budgets, bank links, services, device history, starting over and the bottom spacer below the sync actions. */
private fun LazyListScope.syncCenterDetailItems(
    budgetOverview: List<BudgetSyncOverview>,
    bankLinks: List<LinkedAccount>,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    state: AppState,
    onReset: () -> Unit,
) {
    if (budgetOverview.size > 1) {
        item(key = "sync-center-budgets") {
            SyncCenterBudgets(budgetOverview, mobileSession) { navigation.open(AppRoute.SWITCH_BUDGET) }
        }
    }
    if (bankLinks.isNotEmpty()) {
        item(key = "sync-center-bank-links") {
            SyncCenterBankLinks(bankLinks, mobileSession) { navigation.open(AppRoute.BANK_CONNECTIONS) }
        }
    }
    item(key = "sync-center-services") {
        SyncCenterServices(mobileSession) { navigation.open(AppRoute.SETTINGS) }
    }
    item(key = "sync-center-history") { DeviceWriteHistory(state, mobileSession) }
    if (mobileSession.isAuthenticated && !state.readOnlyMode) {
        item(key = "sync-center-start-over") { SyncCenterStartOver(enabled = !mobileSession.isSyncing, onReset = onReset) }
    }
    item(key = "sync-center-bottom-spacer") { Spacer(Modifier.height(72.dp)) }
}

/** Loads linked bank accounts for the budget once signed in. */
@Composable
private fun SyncCenterLinkedAccountsEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(state.selectedBudgetId, mobileSession.isAuthenticated) {
        if (mobileSession.isAuthenticated) {
            runCatching {
                mobileSession.banking.loadLinkedAccounts(
                    state.selectedBudgetId,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            }
        }
    }
}

/** Notice asking to update the app or the server when the server's capabilities require it. */
private fun LazyListScope.serverUpdateNoticeItems(mobileSession: TandemMobileSession) {
    val capabilities = mobileSession.serverCapabilities
    if (capabilities?.clientUpdateRequired == true) {
        item(key = "sync-center-app-update") {
            SyncNoticeCard(
                Lucide.TriangleAlert,
                tandemPalette.warning,
                stringResource(Res.string.sync_center_update_app_title),
                stringResource(Res.string.sync_center_update_app_detail),
                onClick = null,
            )
        }
    } else if (capabilities?.isLegacy == true) {
        item(key = "sync-center-server-update") {
            SyncNoticeCard(
                Lucide.TriangleAlert,
                tandemPalette.warning,
                stringResource(Res.string.sync_center_update_server_title),
                stringResource(Res.string.sync_center_update_server_detail),
                onClick = null,
            )
        }
    }
}

@Composable
private fun rememberBudgetSyncOverview(
    state: AppState,
    mobileSession: TandemMobileSession,
): State<List<BudgetSyncOverview>> =
    produceState(
        emptyList<BudgetSyncOverview>(),
        mobileSession.budgets,
        mobileSession.pendingWrites,
        mobileSession.localSyncState,
        state.selectedBudgetId,
    ) { value = mobileSession.budgetSyncOverview(state.selectedBudgetId) }

private suspend fun retryFailedSyncWork(
    state: AppState,
    mobileSession: TandemMobileSession,
    onFinished: () -> Unit,
) {
    try {
        mobileSession.retryFailedWork(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() })
    } finally {
        onFinished()
    }
}

/** Asks before replacing this device's copy of the budget, saying what happens to edits Actual doesn't have yet. */
@Composable
private fun DownloadAgainDialog(
    mobileSession: TandemMobileSession,
    budgetId: String,
    password: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val check by produceState<Pair<Int, UiText?>?>(null, budgetId, password) {
        value = mobileSession.unsentChangeCount(budgetId) to mobileSession.downloadAgainBlocker(budgetId, password)
    }
    val (count, blocker) = check ?: return
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_download_again_title),
        message = downloadAgainMessage(count, blocked = blocker != null),
        confirmLabel = stringResource(Res.string.sync_download_again_confirm),
        dismissLabel = stringResource(Res.string.sync_download_again_dismiss),
        enabled = blocker == null,
        content = blocker?.let { message -> { InlineMessage(message.resolve(), InlineMessageKind.WARNING) } },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
internal fun downloadAgainMessage(
    count: Int,
    blocked: Boolean,
): String =
    listOfNotNull(
        stringResource(Res.string.sync_download_again_lead),
        when {
            blocked -> null
            count == 0 -> stringResource(Res.string.sync_download_again_nothing_unsent)
            else -> pluralStringResource(Res.plurals.sync_download_again_unsent, count, count)
        },
    ).joinToString(" ")
