@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.navigation.openNeedsReview
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.SyncRecovery
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.mustKeepCopyOf
import app.tandemforactual.ui.core.session.syncRecovery
import app.tandemforactual.ui.core.session.unsentRead
import app.tandemforactual.ui.core.session.waitingEditCount
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.budgetDisplayNameForHeader

/** Overview card wired to the session: recovery, sync, pending changes and the first item needing review. */
@Composable
internal fun SyncCenterOverview(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    work: SyncCenterWork,
    onSyncNow: () -> Unit,
    onDownloadAgain: () -> Unit,
) {
    val deviceOnline by DeviceConnectivity.online.collectAsState()
    val keepsCopy = mobileSession.mustKeepCopyOf(state.selectedBudgetId)
    val budgetReplaced = state.selectedBudgetId in mobileSession.replacedBudgets
    val replacedBeforeSyncing = budgetReplaced && mobileSession.syncError == null
    val recovery =
        mobileSession.syncRecovery.takeUnless { replacedBeforeSyncing || (keepsCopy && it == SyncRecovery.DOWNLOAD_AGAIN) }
            ?: SyncRecovery.CHOOSE_BUDGET
    SyncOverviewCard(
        budgetName = budgetDisplayNameForHeader(state.selectedBudget),
        sample = isDemoBudgetId(state.selectedBudgetId),
        attentionCount = work.attentionCount,
        waitingCount = work.waitingCount,
        unsentRead = mobileSession.unsentRead(state.selectedBudgetId),
        isSyncing = mobileSession.isSyncing,
        connection =
            SyncConnection(
                serverReachable = !mobileSession.serverUnreachable,
                deviceOnline = deviceOnline,
                serverHost = serverAddressHost(state.serverUrl).takeIf { it.isNotBlank() },
                budgetReplaced = budgetReplaced,
                onlyPlansWaiting = mobileSession.waitingEditCount(state.selectedBudgetId, extensionRecords = 0) == 0,
            ),
        syncError = mobileSession.syncError?.resolve(),
        syncRecovery = recovery,
        onRecover = {
            when (recovery) {
                SyncRecovery.SIGN_IN -> navigation.open(AppRoute.SIGN_IN)
                SyncRecovery.CHECK_SERVER -> navigation.open(AppRoute.SERVER_ADDRESS)
                SyncRecovery.CHOOSE_BUDGET -> navigation.open(AppRoute.SWITCH_BUDGET)
                SyncRecovery.RETRY -> onSyncNow()
                SyncRecovery.DOWNLOAD_AGAIN -> onDownloadAgain()
            }
        },
        lastSyncedAtEpochMs = mobileSession.localSyncState?.lastSyncedAtEpochMs,
        nowEpochMilliseconds = mobileSession.nowEpochMillis(),
        onSyncNow = onSyncNow.takeIf { !mobileSession.isSyncing },
        onPendingClick = { navigation.open(AppRoute.PENDING_CHANGES) },
        onReviewClick = {
            if (!openNeedsReview(
                    state,
                    navigation,
                    work.transactionsNeedingReview.firstOrNull(),
                    work.schedulesNeedingReview.firstOrNull(),
                    work.budgetMutationReviews.firstOrNull(),
                    scheduleBudgetReplaced = budgetReplaced,
                )
            ) {
                navigation.open(AppRoute.CONFLICT_INBOX)
            }
        },
    )
}
