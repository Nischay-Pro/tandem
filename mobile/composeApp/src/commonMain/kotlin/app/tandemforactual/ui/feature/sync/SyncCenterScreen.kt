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
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.DeviceCopyChanges
import app.tandemforactual.api.client.successorOf
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformAppVersionName
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.BudgetSyncOverview
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetSyncOverview
import app.tandemforactual.ui.core.session.copyOnlyChanges
import app.tandemforactual.ui.core.session.downloadAgainBlocker
import app.tandemforactual.ui.core.session.downloadBudgetAgainOrKeepChanges
import app.tandemforactual.ui.core.session.earlierCopiesWithChanges
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.hasVaultPlanning
import app.tandemforactual.ui.core.session.mustKeepCopyOf
import app.tandemforactual.ui.core.session.newerActual
import app.tandemforactual.ui.core.session.retryFailedWork
import app.tandemforactual.ui.core.session.serverUpdateNotices
import app.tandemforactual.ui.core.session.unsentChangeCount
import app.tandemforactual.ui.core.session.unsyncedPlanningRecords
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.NewerActualNotice
import app.tandemforactual.ui.core.ui.undismissed
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_recovery_choose_budget
import app.tandemforactual.ui.generated.resources.sync_center_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_download_again_confirm
import app.tandemforactual.ui.generated.resources.sync_download_again_copy_only
import app.tandemforactual.ui.generated.resources.sync_download_again_copy_only_unknown
import app.tandemforactual.ui.generated.resources.sync_download_again_dismiss
import app.tandemforactual.ui.generated.resources.sync_download_again_gone_plans
import app.tandemforactual.ui.generated.resources.sync_download_again_gone_title
import app.tandemforactual.ui.generated.resources.sync_download_again_lead
import app.tandemforactual.ui.generated.resources.sync_download_again_nothing_unsent
import app.tandemforactual.ui.generated.resources.sync_download_again_replaces_set_aside
import app.tandemforactual.ui.generated.resources.sync_download_again_title
import app.tandemforactual.ui.generated.resources.sync_download_again_unsent
import app.tandemforactual.ui.generated.resources.sync_download_again_unsynced_plans
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    onOpenBudget: (BudgetCatalogItem) -> Unit,
) {
    if (state.selectedBudgetId.isBlank()) {
        NoBudgetChosen(navigation)
        return
    }
    val work = syncCenterWork(state, mobileSession)
    val scope = rememberCoroutineScope()
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    val retryable =
        work.transactionsNeedingReview.count { it.status == UNCERTAIN_STATUS } + bankLinks.count { it.failure != null } +
            (if (mobileSession.planning.syncStatus.retryable) 1 else 0)
    val conflictCount = work.transactionsNeedingReview.count { it.status == CONFLICT_STATUS }
    var retrying by remember { mutableStateOf(false) }
    var confirmingDownload by remember { mutableStateOf(false) }
    val budgetOverview by rememberBudgetSyncOverview(state, mobileSession)
    val versionNotices = serverUpdateNotices(mobileSession.serverVersions, platformAppVersionName())
    SyncCenterLinkedAccountsEffect(state, mobileSession)
    PageLazyColumn {
        serverVersionNoticeItems(versionNotices)
        state.undismissed(newerActual(mobileSession.serverVersions))?.let { newer ->
            item(key = "sync-center-actual-newer") { NewerActualNotice(newer, state) }
        }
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
    if (confirmingDownload) DownloadAgainConfirmation(state, mobileSession, navigation, onOpenBudget) { confirmingDownload = false }
}

@Composable
private fun NoBudgetChosen(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.sync_choose_budget_title),
            stringResource(Res.string.sync_center_choose_budget_detail),
            actionLabel = stringResource(Res.string.sync_choose_budget_action),
            onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
        )
    }
}

@Composable
private fun DownloadAgainConfirmation(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onOpenBudget: (BudgetCatalogItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val vault = LocalEncryptedBudgetVault.current
    val password = state.encryptedPassword
    if (mobileSession.mustKeepCopyOf(state.selectedBudgetId)) {
        LaunchedEffect(Unit) {
            onDismiss()
            navigation.open(AppRoute.SWITCH_BUDGET)
        }
        return
    }
    DownloadAgainDialog(mobileSession, state.selectedBudgetId, password, onDismiss = onDismiss) {
        onDismiss()
        val budget = BudgetCatalogItem(state.selectedBudgetId, state.selectedBudget, state.selectedBudgetEncrypted)
        mobileSession.sessionScope.launch {
            val successor = expectedResult { mobileSession.apiClient.successorOf(budget.budgetId) }.getOrNull()
            val downloaded = mobileSession.downloadBudgetAgainOrKeepChanges(budget.budgetId, vault, password) != null
            withContext(Dispatchers.Main) {
                if (downloaded && state.selectedBudgetId == budget.budgetId) {
                    val replaced = budget.budgetId in mobileSession.replacedBudgets
                    val removed = mobileSession.cachedBudgets.none { it.budgetId == budget.budgetId }
                    val next = if (replaced) successor.takeIf { removed } else budget
                    if (next == null) navigation.open(AppRoute.SWITCH_BUDGET) else onOpenBudget(next)
                }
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
        SyncCenterServices(
            state,
            mobileSession,
            onRecoveryKey = { request ->
                state.recoveryKeyRequest = request
                navigation.open(AppRoute.PLANNING_RECOVERY_KEY)
            },
            onSyncPreferences = { navigation.open(AppRoute.SYNC_PREFERENCES) },
            onReceiptPhotos = { navigation.open(AppRoute.RECEIPT_PHOTOS) },
            onBudgetPassword = onReset,
        )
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
        mobileSession.hiddenSyncFailures,
        mobileSession.unsentInCopy[state.selectedBudgetId],
        mobileSession.budgetQueue.budgetQueueLoaded,
        mobileSession.unreadableCopies,
        state.selectedBudgetId,
    ) { value = mobileSession.budgetSyncOverview(state.selectedBudgetId) { value = it } }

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

private data class DownloadAgainCheck(
    val unsent: Int,
    val blocker: UiText?,
    val copyOnly: DeviceCopyChanges?,
    val replacesEarlierCopy: Boolean,
    val unsyncedPlans: Boolean,
    val onlyKeepsPlans: Boolean,
)

/** Asks before replacing this device's copy of the budget, saying what happens to edits Actual doesn't have yet. */
@Composable
private fun DownloadAgainDialog(
    mobileSession: TandemMobileSession,
    budgetId: String,
    password: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val check by produceState<DownloadAgainCheck?>(null, budgetId, password) {
        value =
            DownloadAgainCheck(
                mobileSession.unsentChangeCount(budgetId),
                mobileSession.downloadAgainBlocker(budgetId, password),
                mobileSession.copyOnlyChanges(budgetId, password),
                mobileSession.earlierCopiesWithChanges(setOf(budgetId)).isNotEmpty(),
                mobileSession.unsyncedPlanningRecords().any { it.budgetId == budgetId },
                budgetId in mobileSession.replacedBudgets && mobileSession.hasVaultPlanning(budgetId),
            )
    }
    val answer = check
    if (answer?.onlyKeepsPlans == true) {
        ReplacedWithPlansDialog(onDismiss, onConfirm)
        return
    }
    val warnings =
        answer
            ?.let { found ->
                listOfNotNull(
                    found.blocker?.resolve() ?: copyOnlyWarning(found.copyOnly),
                    stringResource(Res.string.sync_download_again_replaces_set_aside)
                        .takeIf { found.blocker == null && found.replacesEarlierCopy },
                )
            }.orEmpty()
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_download_again_title),
        message =
            answer?.let { downloadAgainMessage(it.unsent, it.blocker != null, it.copyOnly?.count != 0, it.unsyncedPlans) }
                ?: stringResource(Res.string.sync_download_again_lead),
        confirmLabel = stringResource(Res.string.sync_download_again_confirm),
        dismissLabel = stringResource(Res.string.sync_download_again_dismiss),
        // Reading what only this device holds can wait on a server that doesn't answer, so the dialog opens first.
        enabled = answer != null && answer.blocker == null,
        content = {
            if (answer == null) {
                TandemLoadingIndicator(Modifier.size(TandemIconSize.medium), tandemPalette.accent, TandemSpacing.xxSmall)
            }
            warnings.forEach { InlineMessage(it, InlineMessageKind.WARNING) }
        },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

/** A budget the server no longer has gets no fresh download, so its plans keep this copy and another budget is chosen. */
@Composable
private fun ReplacedWithPlansDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_download_again_gone_title),
        message = stringResource(Res.string.sync_download_again_gone_plans),
        confirmLabel = stringResource(Res.string.session_sync_recovery_choose_budget),
        dismissLabel = stringResource(Res.string.sync_download_again_dismiss),
        confirmTone = TandemActionButtonTone.PRIMARY,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Says that setting the copy aside can leave changes only there, with how many once that's certain; null when it can't.
 * No [changes] means the copy couldn't be read to tell.
 */
@Composable
internal fun copyOnlyWarning(changes: DeviceCopyChanges?): String? =
    when {
        changes?.count == 0 -> null
        changes?.exact == true -> pluralStringResource(Res.plurals.sync_download_again_copy_only, changes.count, changes.count)
        else -> stringResource(Res.string.sync_download_again_copy_only_unknown)
    }

@Composable
internal fun downloadAgainMessage(
    count: Int,
    blocked: Boolean,
    onlyInCopy: Boolean = false,
    unsyncedPlans: Boolean = false,
): String =
    listOfNotNull(
        stringResource(Res.string.sync_download_again_lead),
        when {
            blocked || (count == 0 && onlyInCopy) -> null
            count == 0 && unsyncedPlans -> stringResource(Res.string.sync_download_again_unsynced_plans)
            count == 0 -> stringResource(Res.string.sync_download_again_nothing_unsent)
            else -> pluralStringResource(Res.plurals.sync_download_again_unsent, count, count)
        },
    ).joinToString(" ")
