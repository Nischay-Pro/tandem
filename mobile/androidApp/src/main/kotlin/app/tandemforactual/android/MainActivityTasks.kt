@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.android

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import app.tandemforactual.android.capture.AndroidNotificationAccess
import app.tandemforactual.android.tasker.TaskerApps
import app.tandemforactual.android.watch.AndroidWatchLinking
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.ui.app.AuthReturnEvents
import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.ScreenshotScript
import app.tandemforactual.ui.app.receiveSharedFile
import app.tandemforactual.ui.core.automation.LocalAutomationApps
import app.tandemforactual.ui.core.automation.LocalNotificationAccess
import app.tandemforactual.ui.core.platform.LocalWatchLink
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.platform.preloadStringTables
import app.tandemforactual.ui.core.platform.stringTablesProvided
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LanAccess
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.LocalBankIcons
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.core.session.bankIcons
import app.tandemforactual.ui.core.session.planning.LocalCryptoMarket
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import app.tandemforactual.ui.core.session.planning.cryptoMarket
import app.tandemforactual.ui.core.watch.WatchPairing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Scheduling, notification channel and permission work handed off the main thread, run one at a time in order. */
internal val platformWork = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

/** Schemes of a statement opened with Tandem from a file manager or mail app, rather than a link into the app. */
private val FILE_SCHEMES = setOf("content", "file")

private const val STALE_SHARED_FILE_MILLIS = 60L * 60 * 1000

/** Reads what the first screens need (string tables, the stored sign-in) early, and keeps set-up off the main thread. */
internal fun ComponentActivity.warmUpOffMainThread(deviceCredentialStore: AndroidDeviceCredentialStore) {
    platformWork.launch { BudgetSystemNotifications.initialize(applicationContext) }
    lifecycleScope.launch(Dispatchers.IO) { preloadStringTables(applicationContext) }
    lifecycleScope.launch(Dispatchers.IO) {
        runCatching { deviceCredentialStore.read() }
        runCatching { AndroidDeviceCredentialStore(applicationContext, BACKGROUND_KEY_STORE).read() }
    }
    lifecycleScope.launch(Dispatchers.IO) { removeStaleSharedFiles() }
}

/** Exports and receipt photos are shared from the cache; once they're old, nothing still needs to read them. */
private fun Context.removeStaleSharedFiles() {
    val cutoff = System.currentTimeMillis() - STALE_SHARED_FILE_MILLIS
    listOf("exports", "receipts").forEach { folder ->
        java.io
            .File(cacheDir, folder)
            .listFiles()
            ?.filter { it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }
}

/** The device services the app's screens read from composition locals. */
@Composable
internal fun ProvideDeviceServices(
    applicationContext: Context,
    lanAccess: LanAccess,
    content: @Composable () -> Unit,
) {
    val backupSecrets =
        remember {
            BackupSecrets(
                AndroidDeviceCredentialStore(applicationContext, BACKUP_PASSPHRASE_STORE),
                AndroidDeviceCredentialStore(applicationContext, BACKUP_WEBDAV_STORE),
            )
        }
    val bankIcons =
        remember { bankIcons(applicationContext.filesDir.resolve("bank-icons").path) { System.currentTimeMillis() } }
    val planningFolders =
        remember {
            val open = { location: String -> DevicePlanningFolder(PlanningFolderFiles(applicationContext, location.toUri())) }
            PlanningFolders(PlanningFolderKind.DEVICE, open)
        }
    CompositionLocalProvider(
        stringTablesProvided(),
        LocalBackupSecrets provides backupSecrets,
        LocalPlanningFolders provides planningFolders,
        LocalBankIcons provides bankIcons,
        LocalCryptoMarket provides remember { cryptoMarket(applicationContext.cacheDir.resolve("coinlore-coins.json").path) },
        LocalLanAccess provides lanAccess,
        LocalWatchLink provides WatchPairing,
        LocalWatchLinking provides remember { AndroidWatchLinking(applicationContext) },
        LocalAutomationApps provides remember { TaskerApps(applicationContext) },
        LocalNotificationAccess provides remember { AndroidNotificationAccess(applicationContext) },
        content = content,
    )
}

internal fun ComponentActivity.screenshotScript(): ScreenshotScript? {
    val extras = intent?.extras?.takeIf { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    return extras?.let { ScreenshotScript.from(it.keySet().associateWith { key -> it.getString(key) }) }
}

internal fun Context.shareCrashReport(text: String) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_report_subject))
            .putExtra(Intent.EXTRA_TEXT, text)
    val chooser =
        Intent
            .createChooser(send, null)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, MainActivity::class.java)))
    startActivity(chooser)
}

internal fun ComponentActivity.handleQuickAction(intent: Intent?) {
    when {
        intent?.action == Intent.ACTION_VIEW && intent.data?.scheme in FILE_SCHEMES -> {
            intent.data?.let { receiveSharedFile(this, it, intent.type, lifecycleScope) }
        }

        intent?.action == Intent.ACTION_VIEW -> {
            intent.dataString?.let { link ->
                if (!QuickActionEvents.openLink(link)) {
                    intent.data = null
                    AuthReturnEvents.publish(link)
                }
            }
        }

        intent?.action == ACTION_ADD_TRANSACTION -> {
            QuickActionEvents.requestAddTransaction(intent.getStringExtra(EXTRA_WIDGET_ACCOUNT))
        }

        intent?.action == Intent.ACTION_SEND -> {
            receiveShare(intent)
        }
    }
}

private fun ComponentActivity.receiveShare(intent: Intent) {
    val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
    if (stream != null && receiveSharedFile(this, stream, intent.type, lifecycleScope)) return
    if (intent.type?.startsWith("text/") == true) {
        listOf(Intent.EXTRA_HTML_TEXT, Intent.EXTRA_TEXT)
            .firstNotNullOfOrNull { key -> intent.getCharSequenceExtra(key)?.toString()?.takeIf { it.isNotBlank() } }
            ?.let(QuickActionEvents::shareText)
    }
}

internal fun Context.hasNotificationPermission(): Boolean =
    BudgetSystemNotifications.notificationsEnabled(this) && hasRuntimeNotificationPermission()

internal fun Context.hasRuntimeNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

internal fun Context.openNotificationSettings() {
    val intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
    startActivity(intent)
}
