package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.ui.app.ScreenshotScript
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.CrashReports
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.DeviceErasure
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.design.theme.TabletopFold
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The platform hooks and storage the host passes to the app shell. */
internal class ShellEnvironment(
    val deviceName: String,
    val database: TandemDatabase?,
    val deviceCredentialStore: DeviceCredentialStore?,
    val nowEpochMillis: () -> Long,
    val allowInsecurePrivateNetwork: Boolean,
    val onBackgroundSyncSettingsChanged: ((enabled: Boolean, network: SyncNetwork, budgetId: String) -> Unit)?,
    val onSystemAppearanceChanged: ((isDark: Boolean, followsSystem: Boolean) -> Unit)?,
    val onRequestNotificationPermission: (() -> Unit)?,
    val onOpenNotificationSettings: (() -> Unit)?,
    val notificationPermissionEnabled: Boolean?,
    val onToggleNotificationPermission: ((Boolean) -> Unit)?,
    val onStartupComplete: (() -> Unit)?,
    val appResumeEvents: Flow<Unit>,
    val presence: AppPresence,
    val networkRestoredEvents: Flow<Unit>,
    val deviceAuthenticator: DeviceAuthenticator?,
    val encryptedBudgetVault: EncryptedBudgetVault?,
    val currentNetwork: StateFlow<NetworkKind?>,
    val crashReports: CrashReports?,
    val onShareText: ((String) -> Unit)?,
    val windowHinge: StateFlow<WindowHinge?>,
    val screenshotScript: ScreenshotScript?,
    val actualBudgetFiles: ActualBudgetFiles?,
    val planningKeyStore: DeviceCredentialStore?,
    val postLocalAlert: ((LocalAlert) -> Unit)?,
    val backgroundBudgetKeyStore: DeviceCredentialStore? = null,
    /** Opens an OpenID provider's page in the platform's sign-in browser, which hands the callback only to Tandem. */
    val openSignInPage: ((url: String, onCancelled: () -> Unit) -> Unit)? = null,
    val onAppSwitcherPrivacyChanged: ((hidden: Boolean) -> Unit)? = null,
    val tabletopFold: StateFlow<TabletopFold?> = MutableStateFlow(null),
    val onAutomaticBackupSettingsChanged: ((AutomaticBackupSettings) -> Unit)? = null,
    /** Sign-ins to the other servers this device stays signed in to. */
    val savedServerStore: DeviceCredentialStore? = null,
    /** Clears notifications, widgets, the watch and search once the open budget's owner is no longer signed in. */
    val onBudgetOwnerChanged: (() -> Unit)? = null,
    val deviceErasure: DeviceErasure? = null,
    /** Takes the alerts of a budget that is no longer open out of the notification tray. */
    val onBudgetClosed: (() -> Unit)? = null,
)
