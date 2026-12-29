@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.app.shell.AppShell
import app.tandemforactual.ui.app.shell.ShellEnvironment
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.platform.DeviceConnectivityMonitor
import app.tandemforactual.ui.core.platform.LocalAppOnScreen
import app.tandemforactual.ui.core.platform.WithoutExtractedKeyboard
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.CrashReports
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.DeviceErasure
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.theme.TabletopFold
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun TandemApp(
    deviceName: String = "This device",
    database: TandemDatabase? = null,
    deviceCredentialStore: DeviceCredentialStore? = null,
    nowEpochMillis: () -> Long = { 0L },
    allowInsecurePrivateNetwork: Boolean = false,
    onBackgroundSyncSettingsChanged: ((enabled: Boolean, network: SyncNetwork, budgetId: String) -> Unit)? = null,
    onSystemAppearanceChanged: ((isDark: Boolean, followsSystem: Boolean) -> Unit)? = null,
    onRequestNotificationPermission: (() -> Unit)? = null,
    onOpenNotificationSettings: (() -> Unit)? = null,
    notificationPermissionEnabled: Boolean? = null,
    onToggleNotificationPermission: ((Boolean) -> Unit)? = null,
    onStartupComplete: (() -> Unit)? = null,
    appResumeEvents: Flow<Unit> = emptyFlow(),
    /** Whether the app is on screen; periodic sync runs only then. */
    presence: AppPresence = remember { AppPresence() },
    networkRestoredEvents: Flow<Unit> = emptyFlow(),
    deviceAuthenticator: DeviceAuthenticator? = null,
    encryptedBudgetVault: EncryptedBudgetVault? = null,
    currentNetwork: StateFlow<NetworkKind?> = MutableStateFlow(null),
    crashReports: CrashReports? = null,
    onShareText: ((String) -> Unit)? = null,
    windowHinge: StateFlow<WindowHinge?> = MutableStateFlow(null),
    screenshotScript: ScreenshotScript? = null,
    actualBudgetFiles: ActualBudgetFiles? = null,
    planningKeyStore: DeviceCredentialStore? = null,
    postLocalAlert: ((LocalAlert) -> Unit)? = null,
    backgroundBudgetKeyStore: DeviceCredentialStore? = null,
    openSignInPage: ((url: String, onCancelled: () -> Unit) -> Unit)? = null,
    onAppSwitcherPrivacyChanged: ((hidden: Boolean) -> Unit)? = null,
    tabletopFold: StateFlow<TabletopFold?> = MutableStateFlow(null),
    onAutomaticBackupSettingsChanged: ((AutomaticBackupSettings) -> Unit)? = null,
    savedServerStore: DeviceCredentialStore? = null,
    onBudgetOwnerChanged: (() -> Unit)? = null,
    deviceErasure: DeviceErasure? = null,
    onBudgetClosed: (() -> Unit)? = null,
) {
    AppEnvironment(presence) {
        AppShell(
            ShellEnvironment(
                deviceName,
                database,
                deviceCredentialStore,
                nowEpochMillis,
                allowInsecurePrivateNetwork,
                onBackgroundSyncSettingsChanged,
                onSystemAppearanceChanged,
                onRequestNotificationPermission,
                onOpenNotificationSettings,
                notificationPermissionEnabled,
                onToggleNotificationPermission,
                onStartupComplete,
                appResumeEvents,
                presence,
                networkRestoredEvents,
                deviceAuthenticator,
                encryptedBudgetVault,
                currentNetwork,
                crashReports,
                onShareText,
                windowHinge,
                screenshotScript,
                actualBudgetFiles,
                planningKeyStore,
                postLocalAlert,
                backgroundBudgetKeyStore,
                openSignInPage,
                onAppSwitcherPrivacyChanged,
                tabletopFold = tabletopFold,
                onAutomaticBackupSettingsChanged = onAutomaticBackupSettingsChanged,
                savedServerStore = savedServerStore,
                onBudgetOwnerChanged = onBudgetOwnerChanged,
                deviceErasure = deviceErasure,
                onBudgetClosed = onBudgetClosed,
            ),
        )
    }
}

/** The services every screen of the app relies on: connectivity, whether the app is on screen, and a plain keyboard. */
@Composable
private fun AppEnvironment(
    presence: AppPresence,
    content: @Composable () -> Unit,
) {
    DeviceConnectivityMonitor()
    CompositionLocalProvider(LocalAppOnScreen provides presence.onScreen) { WithoutExtractedKeyboard(content) }
}

internal fun AppRoute.isTransactionForm(): Boolean = this == AppRoute.NEW_TRANSACTION || this == AppRoute.EDIT_TRANSACTION

/** Screens that draw behind the system bars and bring their own way out. */
internal fun AppRoute.isFullScreen(): Boolean = this == AppRoute.YEAR_REVIEW

internal fun AppRoute.showsBottomNavigation(): Boolean =
    when (this) {
        AppRoute.STARTUP,
        AppRoute.WELCOME,
        AppRoute.SWITCH_BUDGET,
        AppRoute.SERVER_ADDRESS,
        AppRoute.SIGN_IN,
        AppRoute.BUDGET_CHOOSER,
        AppRoute.BUDGET_UNLOCK,
        AppRoute.FIRST_SYNC,
        AppRoute.PERMISSIONS,
        AppRoute.PERSONALIZE,
        AppRoute.SETUP_COMPLETE,
        AppRoute.YEAR_REVIEW,
        AppRoute.NEW_TRANSACTION,
        AppRoute.EDIT_TRANSACTION,
        AppRoute.CHOOSE_PAYEE,
        AppRoute.CHOOSE_CATEGORY,
        AppRoute.RETIREMENT_SETUP,
        -> false

        else -> true
    }

internal fun AppRoute.isReportDetail(): Boolean = this == AppRoute.REPORT_DETAIL

internal fun <T> isBackPreviewStale(
    preview: T?,
    gestureOrigin: T?,
    current: T,
): Boolean = preview != null && gestureOrigin != current && preview != current
