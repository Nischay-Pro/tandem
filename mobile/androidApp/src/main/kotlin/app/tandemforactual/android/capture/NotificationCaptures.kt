package app.tandemforactual.android.capture

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import app.tandemforactual.android.AndroidDeviceCredentialStore
import app.tandemforactual.android.AndroidInboxFile
import app.tandemforactual.android.PLANNING_KEY_STORE
import app.tandemforactual.android.R
import app.tandemforactual.android.ReadOnlyNotifications
import app.tandemforactual.android.TandemProcess
import app.tandemforactual.android.postCaptureFailed
import app.tandemforactual.android.tasker.AutomationCalls
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.readOnlyReason
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.ui.core.automation.CapturedPayment
import app.tandemforactual.ui.core.automation.NotificationAccess
import app.tandemforactual.ui.core.automation.NotificationCapture
import app.tandemforactual.ui.core.automation.NotificationSourceApp
import app.tandemforactual.ui.core.automation.captureNotificationPayment
import app.tandemforactual.ui.core.automation.hidesNames
import app.tandemforactual.ui.core.automation.rememberCapturedPayment
import app.tandemforactual.ui.core.automation.sealNotificationPayment
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Holds payments read from notifications under To approve, one at a time so a repeat is always seen. */
internal object NotificationCaptures {
    private val lock = Mutex()

    suspend fun capture(
        context: Context,
        packageName: String,
        text: String,
    ) {
        lock.withLock {
            val main = TandemProcess.database(context)
            // Data this version can't open takes no payment; the app says why when it's opened.
            val preferences = runCatching { AppPreferencesStore(main).read() }.getOrNull() ?: return
            val budgetId = if (NotificationCapture.allows(preferences, packageName)) sharedBudgetId(preferences) else null
            val readOnly = budgetId?.let { readOnlyReason(preferences, it) }
            when {
                budgetId == null || readOnly == ReadOnlyReason.SAMPLE_BUDGET -> Unit
                readOnly != null -> ReadOnlyNotifications.refused(context)
                else -> captureInto(context, main, AutomationTarget(budgetId, preferences["selectedBudgetEncrypted"] == "true"), text)
            }
        }
    }

    private suspend fun captureInto(
        context: Context,
        main: TandemDatabase,
        target: AutomationTarget,
        text: String,
    ) {
        val now = System.currentTimeMillis()
        val captured =
            try {
                ReadOnlyNotifications.refusing(context) { add(context, target, text, now) }
            } catch (error: AutomationException) {
                if (error.code != AutomationErrorCode.READ_ONLY) tellNotSaved(context, main, target, text, error)
                null
            } ?: return
        rememberCapturedPayment(main, captured, now)
        if (!captured.added.sealed) AutomationCalls.requestSync(context)
    }

    /** The bank's words and the reason name money and accounts, so an encrypted budget's or hidden ones stay out. */
    private suspend fun tellNotSaved(
        context: Context,
        main: TandemDatabase,
        target: AutomationTarget,
        text: String,
        error: AutomationException,
    ) {
        val preferences = AppPreferencesStore(main).read()
        val message =
            if (target.encrypted || preferences["privacyModeEnabled"] == "true") {
                context.getString(R.string.notification_capture_failed)
            } else {
                context.getString(R.string.notification_capture_failed_details, error.loadMessage(preferences.hidesNames()), text)
            }
        runCatching { postCaptureFailed(context, text, message) }
    }

    private suspend fun add(
        context: Context,
        target: AutomationTarget,
        text: String,
        now: Long,
    ): CapturedPayment? {
        val main = TandemProcess.database(context)
        val today = LocalDate.now().toString()
        val database =
            try {
                AutomationCalls.open(context, target)
            } catch (error: AutomationException) {
                if (error.code != AutomationErrorCode.BUDGET_LOCKED) throw error
                val inbox = AndroidInboxFile.forBudget(context, target.budgetId)
                return sealNotificationPayment(main, inbox, target.budgetId, text, today, now)
            }
        return try {
            val keys = AndroidDeviceCredentialStore(context, PLANNING_KEY_STORE)
            captureNotificationPayment(database, main, keys, target.budgetId, text, today, now)
        } finally {
            if (database !== main) database.close()
        }
    }
}

/** Notification access through Android's settings; the listener stays disabled while capture is off. */
internal class AndroidNotificationAccess(
    private val context: Context,
) : NotificationAccess {
    private val component = ComponentName(context, PaymentNotificationListener::class.java)

    override fun granted(): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    override fun openSettings() {
        update(true)
        val detail =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
            } else {
                null
            }
        val opened = detail?.let { start(it) } == true || start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        if (!opened) start(Intent(Settings.ACTION_SETTINGS))
    }

    override fun apps(): List<NotificationSourceApp> {
        val packages = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packages.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packages.queryIntentActivities(launcher, 0)
            }
        return activities
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { NotificationSourceApp(it.activityInfo.packageName, it.loadLabel(packages).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    override fun update(enabled: Boolean) {
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (context.packageManager.getComponentEnabledSetting(component) == state) return
        context.packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
    }

    private fun start(intent: Intent): Boolean =
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
}
