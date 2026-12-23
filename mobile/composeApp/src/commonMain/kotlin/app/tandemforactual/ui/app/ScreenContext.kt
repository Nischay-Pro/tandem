package app.tandemforactual.ui.app

import androidx.compose.ui.platform.UriHandler
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.MerchantIconCatalog
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.feature.activity.ActivityTransactionSortCache
import app.tandemforactual.ui.feature.reports.ReportsDataCache
import kotlinx.coroutines.CoroutineScope

/** Everything the shell hands to a screen; route files read what they need from it. */
internal class ScreenContext(
    val route: AppRoute,
    private val foreground: () -> Boolean,
    val state: AppState,
    val deviceName: String,
    val navigation: AppNavigation,
    val mobileSession: TandemMobileSession,
    val reportsDataCache: ReportsDataCache,
    val onSignIn: () -> Unit,
    val onStartOpenIdSignIn: () -> Unit,
    val onRefreshBudgets: () -> Unit,
    val onPrepareBudgetUnlock: (BudgetCatalogItem) -> Unit,
    val onOpenSelectedBudget: (BudgetCatalogItem) -> Unit,
    val onAppLockOn: () -> Unit,
    val onRetrySync: () -> Unit,
    val backgroundSyncSupported: Boolean,
    val merchantIconMatcher: MerchantIconMatcherPack?,
    val merchantIconMatcherLoadError: String?,
    val merchantIconCatalog: MerchantIconCatalog?,
    val merchantIconCatalogLoadError: String?,
    val liveTransactions: List<TransactionItem>,
    val liveActivityTransactions: List<TransactionItem>,
    val liveUncategorized: List<TransactionItem>,
    val onActivitySelectionTotalChanged: (Long?) -> Unit,
    val activitySortCache: ActivityTransactionSortCache,
    val liveAccounts: List<LiveAccountSummary>,
    val liveSchedules: List<LiveScheduleSummary>,
    val liveBudgetMonth: LiveBudgetMonthSummary?,
    val currentBudgetMonth: LiveBudgetMonthSummary?,
    val onSyncNow: () -> Unit,
    val onBudgetGroupReorderModeChange: (Boolean) -> Unit,
    val onSaveTransaction: (String?, (Boolean) -> Unit) -> Unit,
    val onDeleteTransaction: ((Boolean) -> Unit) -> Unit,
    val onCreateTransaction: (String?, Boolean) -> Unit,
    val onResolveConflict: (String, Boolean, String) -> Unit,
    val onDiscardWrite: (String) -> Unit,
    val onRetryUncertainWrite: (String) -> Unit,
    val onCheckUncertainWriteStatus: (String) -> Unit,
    val onForgetDevice: () -> Unit,
    val onForgetDeviceLocally: () -> Unit,
    val onRequestNotificationPermission: (() -> Unit)?,
    val onOpenNotificationSettings: (() -> Unit)?,
    val notificationPermissionEnabled: Boolean?,
    val onToggleNotificationPermission: ((Boolean) -> Unit)?,
    val scope: CoroutineScope,
    val uriHandler: UriHandler,
) {
    val isForegroundRoute: Boolean get() = foreground()
}

/** The same context for [route] shown in a pane beside its list, navigating through [navigation]. */
internal fun ScreenContext.inPane(
    route: AppRoute,
    navigation: AppNavigation,
): ScreenContext =
    ScreenContext(
        route = route,
        foreground = { isForegroundRoute },
        state = state,
        deviceName = deviceName,
        navigation = navigation,
        mobileSession = mobileSession,
        reportsDataCache = reportsDataCache,
        onSignIn = onSignIn,
        onStartOpenIdSignIn = onStartOpenIdSignIn,
        onRefreshBudgets = onRefreshBudgets,
        onPrepareBudgetUnlock = onPrepareBudgetUnlock,
        onOpenSelectedBudget = onOpenSelectedBudget,
        onAppLockOn = onAppLockOn,
        onRetrySync = onRetrySync,
        backgroundSyncSupported = backgroundSyncSupported,
        merchantIconMatcher = merchantIconMatcher,
        merchantIconMatcherLoadError = merchantIconMatcherLoadError,
        merchantIconCatalog = merchantIconCatalog,
        merchantIconCatalogLoadError = merchantIconCatalogLoadError,
        liveTransactions = liveTransactions,
        liveActivityTransactions = liveActivityTransactions,
        liveUncategorized = liveUncategorized,
        onActivitySelectionTotalChanged = onActivitySelectionTotalChanged,
        activitySortCache = activitySortCache,
        liveAccounts = liveAccounts,
        liveSchedules = liveSchedules,
        liveBudgetMonth = liveBudgetMonth,
        currentBudgetMonth = currentBudgetMonth,
        onSyncNow = onSyncNow,
        onBudgetGroupReorderModeChange = onBudgetGroupReorderModeChange,
        onSaveTransaction = onSaveTransaction,
        onDeleteTransaction = onDeleteTransaction,
        onCreateTransaction = onCreateTransaction,
        onResolveConflict = onResolveConflict,
        onDiscardWrite = onDiscardWrite,
        onRetryUncertainWrite = onRetryUncertainWrite,
        onCheckUncertainWriteStatus = onCheckUncertainWriteStatus,
        onForgetDevice = onForgetDevice,
        onForgetDeviceLocally = onForgetDeviceLocally,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onOpenNotificationSettings = onOpenNotificationSettings,
        notificationPermissionEnabled = notificationPermissionEnabled,
        onToggleNotificationPermission = onToggleNotificationPermission,
        scope = scope,
        uriHandler = uriHandler,
    )
