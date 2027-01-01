@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import app.tandemforactual.data.database.ApplicationSupportUnavailableException
import app.tandemforactual.ui.core.BACKUP_PASSPHRASE_KEYCHAIN
import app.tandemforactual.ui.core.BACKUP_WEBDAV_KEYCHAIN
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.SAVED_SERVERS_KEYCHAIN
import app.tandemforactual.ui.core.platform.IosCrashReports
import app.tandemforactual.ui.core.platform.IosDeviceAuthenticator
import app.tandemforactual.ui.core.platform.IosDeviceCredentialStore
import app.tandemforactual.ui.core.platform.IosDeviceErasure
import app.tandemforactual.ui.core.platform.IosEncryptedBudgetVault
import app.tandemforactual.ui.core.platform.IosNotificationPermissionState
import app.tandemforactual.ui.core.platform.IosPrivacyCover
import app.tandemforactual.ui.core.platform.IosSyncEventSource
import app.tandemforactual.ui.core.platform.IosWatch
import app.tandemforactual.ui.core.platform.LocalWatchLink
import app.tandemforactual.ui.core.platform.SecurityIosKeychainClient
import app.tandemforactual.ui.core.platform.ignoringFloatingKeyboard
import app.tandemforactual.ui.core.platform.iosBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.platform.iosNotificationPermissionState
import app.tandemforactual.ui.core.platform.iosPlanningFolders
import app.tandemforactual.ui.core.platform.iosTandemDatabase
import app.tandemforactual.ui.core.platform.postIosLocalAlert
import app.tandemforactual.ui.core.platform.shareTextOnIos
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.LocalBankIcons
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.bankIcons
import app.tandemforactual.ui.core.session.planning.LocalCryptoMarket
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.cryptoMarket
import kotlin.native.Platform
import kotlin.time.Clock
import kotlinx.coroutines.flow.collect
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIDevice
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

fun mainViewController(
    onBackgroundSyncSettingsChanged: ((Boolean, Boolean, String) -> Unit)? = null,
    onSystemAppearanceChanged: ((Boolean, Boolean) -> Unit)? = null,
    onRequestNotificationPermission: (() -> Unit)? = null,
    onOpenNotificationSettings: (() -> Unit)? = null,
    onBudgetOwnerChanged: (() -> Unit)? = null,
    onBudgetClosed: (() -> Unit)? = null,
    windowControlsInset: ((UIView) -> Double)? = null,
): UIViewController {
    val database =
        try {
            iosDatabaseProblemViewController()?.let { return it }
            iosTandemDatabase
        } catch (_: ApplicationSupportUnavailableException) {
            return storageUnavailableViewController()
        }
    return createTandemViewController(
        database,
        onBackgroundSyncSettingsChanged,
        onSystemAppearanceChanged,
        onRequestNotificationPermission,
        onOpenNotificationSettings,
        onBudgetOwnerChanged,
        onBudgetClosed,
        windowControlsInset,
    )
}

private fun createTandemViewController(
    database: app.tandemforactual.data.database.TandemDatabase,
    onBackgroundSyncSettingsChanged: ((Boolean, Boolean, String) -> Unit)?,
    onSystemAppearanceChanged: ((Boolean, Boolean) -> Unit)?,
    onRequestNotificationPermission: (() -> Unit)?,
    onOpenNotificationSettings: (() -> Unit)?,
    onBudgetOwnerChanged: (() -> Unit)?,
    onBudgetClosed: (() -> Unit)?,
    windowControlsInset: ((UIView) -> Double)?,
): UIViewController {
    val syncEvents = IosSyncEventSource()
    var privacyCover: IosPrivacyCover? = null
    val controller =
        ComposeUIViewController {
            DisposableEffect(database, syncEvents) {
                onDispose {
                    syncEvents.close()
                    privacyCover?.close()
                }
            }
            val notificationSettings = rememberNotificationSettings(syncEvents, onRequestNotificationPermission, onOpenNotificationSettings)
            IosPlatformLocals(windowControlsInset) {
                Box(Modifier.fillMaxSize().ignoringFloatingKeyboard(), propagateMinConstraints = true) {
                    TandemApp(
                        actualBudgetFiles =
                            remember {
                                app.tandemforactual.data.database
                                    .IosActualBudgetFiles()
                            },
                        planningKeyStore = remember { IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN)) },
                        savedServerStore = remember { IosDeviceCredentialStore(SecurityIosKeychainClient(SAVED_SERVERS_KEYCHAIN)) },
                        backgroundBudgetKeyStore = remember { iosBackgroundBudgetKeyStore() },
                        deviceName = UIDevice.currentDevice.name.ifBlank { UIDevice.currentDevice.model },
                        database = database,
                        deviceCredentialStore = remember { IosDeviceCredentialStore() },
                        deviceAuthenticator = remember { IosDeviceAuthenticator() },
                        encryptedBudgetVault = remember { IosEncryptedBudgetVault() },
                        crashReports = remember { IosCrashReports().also(IosCrashReports::install) },
                        onShareText = ::shareTextOnIos,
                        nowEpochMillis = { Clock.System.now().toEpochMilliseconds() },
                        allowInsecurePrivateNetwork = true,
                        onBackgroundSyncSettingsChanged =
                            onBackgroundSyncSettingsChanged?.let { changed ->
                                { enabled, network, budgetId -> changed(enabled, network == SyncNetwork.WIFI, budgetId) }
                            },
                        onSystemAppearanceChanged = onSystemAppearanceChanged,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        notificationPermissionEnabled = notificationSettings.enabled,
                        onToggleNotificationPermission = notificationSettings.onToggle,
                        presence = syncEvents.presence,
                        appResumeEvents = syncEvents.appResumeEvents,
                        networkRestoredEvents = syncEvents.networkRestoredEvents,
                        screenshotScript = remember { iosScreenshotScript() },
                        postLocalAlert = ::postIosLocalAlert,
                        openSignInPage = ::openSignInPageOnIos,
                        onBudgetOwnerChanged = onBudgetOwnerChanged,
                        onBudgetClosed = onBudgetClosed,
                        deviceErasure = remember { IosDeviceErasure() },
                    )
                }
            }
        }
    privacyCover = IosPrivacyCover(controller)
    return controller
}

@Composable
private fun IosPlatformLocals(
    windowControlsInset: ((UIView) -> Double)?,
    content: @Composable () -> Unit,
) {
    val bankIcons = remember { supportFile("bank-icons")?.let { bankIcons(it) { Clock.System.now().toEpochMilliseconds() } } }
    val coinMarket = remember { cryptoMarket(supportFile("coinlore-coins.json")) }
    val backupSecrets =
        remember {
            BackupSecrets(
                IosDeviceCredentialStore(SecurityIosKeychainClient(BACKUP_PASSPHRASE_KEYCHAIN)),
                IosDeviceCredentialStore(SecurityIosKeychainClient(BACKUP_WEBDAV_KEYCHAIN)),
            )
        }
    CompositionLocalProvider(
        LocalBackupSecrets provides backupSecrets,
        LocalPlanningFolders provides iosPlanningFolders,
        LocalBankIcons provides bankIcons,
        LocalCryptoMarket provides coinMarket,
        LocalWindowControlsInset provides rememberWindowControlsInset(windowControlsInset),
        LocalWatchLink provides IosWatch,
        content = content,
    )
}

/** [name] inside the app's Application Support folder, or null when iOS doesn't give one. */
private fun supportFile(name: String): String? =
    NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
        .firstOrNull()
        ?.let { "$it/$name" }

private data class NotificationPermissionSettings(
    val enabled: Boolean?,
    val onToggle: ((Boolean) -> Unit)?,
)

@Composable
private fun rememberNotificationSettings(
    syncEvents: IosSyncEventSource,
    onRequest: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
): NotificationPermissionSettings {
    val permission = rememberIosNotificationPermission(syncEvents)
    return NotificationPermissionSettings(
        enabled = permission?.enabled.takeIf { onRequest != null && onOpenSettings != null },
        onToggle = notificationPermissionToggle(permission, onRequest, onOpenSettings),
    )
}

@Composable
private fun rememberIosNotificationPermission(syncEvents: IosSyncEventSource): IosNotificationPermissionState? {
    val permission by produceState<IosNotificationPermissionState?>(null, syncEvents) {
        val notificationCenter = UNUserNotificationCenter.currentNotificationCenter()

        fun refresh() {
            notificationCenter.getNotificationSettingsWithCompletionHandler { settings ->
                value = settings?.let { iosNotificationPermissionState(it.authorizationStatus) }
            }
        }

        refresh()
        syncEvents.appResumeEvents.collect { refresh() }
    }
    return permission
}

private fun notificationPermissionToggle(
    permission: IosNotificationPermissionState?,
    onRequest: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
): ((Boolean) -> Unit)? =
    if (onRequest != null && onOpenSettings != null) {
        { enabled ->
            when {
                !enabled || permission?.denied == true -> onOpenSettings.invoke()
                else -> onRequest.invoke()
            }
        }
    } else {
        null
    }

/** Re-reads how far the window controls reach whenever the window resizes, once now and again after UIKit lays out. */
@Composable
private fun rememberWindowControlsInset(measure: ((UIView) -> Double)?): Dp {
    val controller = LocalUIViewController.current
    val windowSize = LocalWindowInfo.current.containerSize
    val inset by produceState(0.dp, measure, windowSize) {
        if (measure == null) return@produceState
        repeat(2) {
            value = measure(controller.view).dp
            withFrameNanos { }
        }
    }
    return inset
}

@OptIn(kotlin.experimental.ExperimentalNativeApi::class)
private fun iosScreenshotScript(): ScreenshotScript? {
    if (!Platform.isDebugBinary) return null
    val environment =
        NSProcessInfo.processInfo.environment.entries
            .associate { (key, value) -> key.toString() to value?.toString() }
    return ScreenshotScript.from(environment)
}
