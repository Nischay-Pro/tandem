package app.tandemforactual.android

import android.Manifest
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyboardShortcutGroup
import android.view.Menu
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import app.tandemforactual.android.capture.AndroidNotificationAccess
import app.tandemforactual.android.tasker.TaskerApps
import app.tandemforactual.android.watch.PhoneWatch
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.ui.app.AuthReturnEvents
import app.tandemforactual.ui.app.KeyboardCommands
import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.ScreenshotScript
import app.tandemforactual.ui.app.TandemApp
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.app.receiveSharedFile
import app.tandemforactual.ui.app.separatingVerticalHinge
import app.tandemforactual.ui.core.automation.LocalAutomationApps
import app.tandemforactual.ui.core.automation.LocalNotificationAccess
import app.tandemforactual.ui.core.platform.LocalWatchLink
import app.tandemforactual.ui.core.platform.preloadStringTables
import app.tandemforactual.ui.core.platform.stringTablesProvided
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.LocalBankIcons
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.bankIcons
import app.tandemforactual.ui.core.session.planning.LocalCryptoMarket
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import app.tandemforactual.ui.core.session.planning.cryptoMarket
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.ui.design.theme.TabletopFold
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private var appStartupComplete = false
    private val deviceAuthenticator by lazy { AndroidDeviceAuthenticator(this) }
    private val deviceCredentialStore by lazy { AndroidDeviceCredentialStore(applicationContext) }
    private val encryptedBudgetVault by lazy { AndroidEncryptedBudgetVault(applicationContext) }
    private var notificationPermissionEnabled by mutableStateOf(false)
    private var openSettingsIfBlocked = false
    private var appSwitcherHidden: Boolean? = null
    private var appliedNightMode: Int? = null
    private var automaticBackupNetwork: SyncNetwork? = null
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationPermissionEnabled = granted && appNotificationsEnabled()
            val blocked =
                !granted &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            if (blocked && openSettingsIfBlocked) openNotificationSettings()
            openSettingsIfBlocked = false
        }
    private val appResumeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val appInForeground = MutableStateFlow(false)
    private val networkRestoredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val syncSignalState = SyncSignalState<Network>()
    private var networkCallbackRegistered = false
    private val currentNetwork = MutableStateFlow<NetworkKind?>(null)
    private val connectivityManager by lazy {
        getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    private val networkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (syncSignalState.onNetworkAvailable(network)) networkRestoredEvents.tryEmit(Unit)
            }

            override fun onLost(network: Network) {
                syncSignalState.onNetworkLost(network)
                currentNetwork.value = null
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                currentNetwork.value =
                    if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                        NetworkKind.UNMETERED
                    } else {
                        NetworkKind.METERED
                    }
            }
        }

    private val crashReports by lazy { AndroidCrashReports(this) }
    private val windowHinge = MutableStateFlow<WindowHinge?>(null)
    private val tabletopFold = MutableStateFlow<TabletopFold?>(null)
    private val signInBrowser = AndroidSignInBrowser(this)
    private val lanAccess = AndroidLanAccess(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen: SplashScreen = installSplashScreen()
        val splashDeadline = SystemClock.uptimeMillis() + MAX_SYSTEM_SPLASH_WAIT_MILLIS
        splashScreen.setKeepOnScreenCondition {
            !appStartupComplete && SystemClock.uptimeMillis() < splashDeadline
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        TandemProcess.installCrashHandler(crashReports::record)
        warmUpOffMainThread()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@MainActivity).windowLayoutInfo(this@MainActivity).collect { info ->
                    windowHinge.value = info.separatingVerticalHinge()
                    val metrics = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(this@MainActivity)
                    tabletopFold.value = info.tabletopFold(metrics.bounds.height().toFloat())
                }
            }
        }
        if (isFreshLaunchIntent(savedInstanceState != null, intent?.flags ?: 0)) handleQuickAction(intent)
        PhoneWatch.start(applicationContext)
        val database = TandemProcess.database(applicationContext)
        showApp(database)
    }

    /** Reads what the first screens need (string tables, the stored sign-in) early, and keeps set-up off the main thread. */
    private fun warmUpOffMainThread() {
        platformWork.launch { BudgetSystemNotifications.initialize(applicationContext) }
        lifecycleScope.launch(Dispatchers.IO) { preloadStringTables(applicationContext) }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { deviceCredentialStore.read() }
            runCatching { AndroidDeviceCredentialStore(applicationContext, BACKGROUND_KEY_STORE).read() }
        }
        lifecycleScope.launch(Dispatchers.IO) { removeStaleSharedFiles() }
    }

    private fun updateAutomaticBackup(settings: AutomaticBackupSettings) {
        val networkChanged = settings.network != automaticBackupNetwork
        automaticBackupNetwork = settings.network
        platformWork.launch {
            AutomaticBackupScheduler.schedule(applicationContext, settings)
            if (networkChanged) AutomaticBackupScheduler.update(applicationContext, settings.network)
        }
    }

    private fun showApp(database: TandemDatabase) {
        setContent {
            val onBackgroundSyncSettingsChanged: (Boolean, SyncNetwork, String) -> Unit =
                remember(applicationContext) {
                    { enabled, network, budgetId ->
                        platformWork.launch { BackgroundBudgetSyncScheduler.update(applicationContext, enabled, network, budgetId) }
                    }
                }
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
                LocalAutomationApps provides remember { TaskerApps(applicationContext) },
                LocalNotificationAccess provides remember { AndroidNotificationAccess(applicationContext) },
            ) {
                TandemApp(
                    onAutomaticBackupSettingsChanged = ::updateAutomaticBackup,
                    actualBudgetFiles =
                        remember { sealedBudgetFiles(applicationContext) },
                    planningKeyStore = remember { AndroidDeviceCredentialStore(applicationContext, "planning_keys") },
                    backgroundBudgetKeyStore =
                        remember { AndroidDeviceCredentialStore(applicationContext, BACKGROUND_KEY_STORE, freshKeyOnWrite = true) },
                    deviceName =
                        Settings.Global
                            .getString(contentResolver, Settings.Global.DEVICE_NAME)
                            ?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "Android device",
                    database = database,
                    deviceCredentialStore = deviceCredentialStore,
                    nowEpochMillis = { System.currentTimeMillis() },
                    allowInsecurePrivateNetwork = true,
                    onBackgroundSyncSettingsChanged = onBackgroundSyncSettingsChanged,
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onOpenNotificationSettings = { openNotificationSettings() },
                    notificationPermissionEnabled = notificationPermissionEnabled,
                    onToggleNotificationPermission = { updateNotificationPermission(it) },
                    onStartupComplete = { appStartupComplete = true },
                    appResumeEvents = appResumeEvents,
                    appInForeground = appInForeground,
                    networkRestoredEvents = networkRestoredEvents,
                    deviceAuthenticator = deviceAuthenticator,
                    encryptedBudgetVault = encryptedBudgetVault,
                    currentNetwork = currentNetwork,
                    crashReports = crashReports,
                    onShareText = { text -> shareText(text) },
                    windowHinge = windowHinge,
                    tabletopFold = tabletopFold,
                    screenshotScript = screenshotScript(),
                    postLocalAlert = { BudgetSystemNotifications.post(applicationContext, it) },
                    openSignInPage = signInBrowser::open,
                    onAppSwitcherPrivacyChanged = ::updateAppSwitcherPrivacy,
                    onSystemAppearanceChanged = ::updateAppNightMode,
                )
            }
        }
    }

    private fun updateAppSwitcherPrivacy(hidden: Boolean) {
        if (appSwitcherHidden == hidden) return
        appSwitcherHidden = hidden
        applyAppSwitcherPrivacy(hidden)
    }

    /** The system draws the splash and window background before Compose, so it must know the in-app theme too. */
    private fun updateAppNightMode(
        isDark: Boolean,
        followsSystem: Boolean,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = appNightMode(isDark, followsSystem)
        if (appliedNightMode == mode) return
        appliedNightMode = mode
        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
    }

    /** Exports and receipt photos are shared from the cache; once they're old, nothing still needs to read them. */
    private fun removeStaleSharedFiles() {
        val cutoff = System.currentTimeMillis() - STALE_SHARED_FILE_MILLIS
        listOf("exports", "receipts").forEach { folder ->
            java.io
                .File(cacheDir, folder)
                .listFiles()
                ?.filter { it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQuickAction(intent)
    }

    private fun screenshotScript(): ScreenshotScript? {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
        val extras = intent?.extras ?: return null
        return ScreenshotScript.from(extras.keySet().associateWith { extras.getString(it) })
    }

    private fun shareText(text: String) {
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

    private fun handleQuickAction(intent: Intent?) {
        when {
            intent?.action == Intent.ACTION_VIEW && intent.data?.scheme in FILE_SCHEMES -> {
                intent.data?.let { receiveSharedFile(this, it, intent.type, lifecycleScope) }
            }

            intent?.action == Intent.ACTION_VIEW -> {
                intent.dataString?.let { link -> if (!QuickActionEvents.openLink(link)) AuthReturnEvents.publish(link) }
            }

            intent?.action == ACTION_ADD_TRANSACTION -> {
                QuickActionEvents.requestAddTransaction(intent.getStringExtra(EXTRA_WIDGET_ACCOUNT))
            }

            intent?.action == Intent.ACTION_SEND -> {
                receiveShare(intent)
            }
        }
    }

    private fun receiveShare(intent: Intent) {
        val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (stream != null && receiveSharedFile(this, stream, intent.type, lifecycleScope)) return
        if (intent.type?.startsWith("text/") == true) {
            listOf(Intent.EXTRA_HTML_TEXT, Intent.EXTRA_TEXT)
                .firstNotNullOfOrNull { key -> intent.getCharSequenceExtra(key)?.toString()?.takeIf { it.isNotBlank() } }
                ?.let(QuickActionEvents::shareText)
        }
    }

    private fun requestNotificationPermission() = askForNotifications(openSettingsIfBlocked = false)

    private fun updateNotificationPermission(enabled: Boolean) {
        if (enabled) askForNotifications(openSettingsIfBlocked = true) else openNotificationSettings()
    }

    private fun askForNotifications(openSettingsIfBlocked: Boolean) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasRuntimeNotificationPermission()
        if (granted) {
            notificationPermissionEnabled = appNotificationsEnabled()
            if (!notificationPermissionEnabled && openSettingsIfBlocked) openNotificationSettings()
            return
        }
        this.openSettingsIfBlocked = openSettingsIfBlocked
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun appNotificationsEnabled(): Boolean = BudgetSystemNotifications.notificationsEnabled(this)

    private fun hasNotificationPermission(): Boolean = appNotificationsEnabled() && hasRuntimeNotificationPermission()

    private fun hasRuntimeNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        platformWork.launch {
            val enabled = hasNotificationPermission()
            withContext(Dispatchers.Main) { notificationPermissionEnabled = enabled }
        }
        if (syncSignalState.onActivityResumed()) appResumeEvents.tryEmit(Unit)
    }

    private fun openNotificationSettings() {
        val intent =
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        startActivity(intent)
    }

    override fun onStart() {
        super.onStart()
        appInForeground.value = true
        AppVisibility.visible = true
        PhoneWatch.checkPairing(this)
        if (!networkCallbackRegistered) {
            syncSignalState.onNetworkStarted(connectivityManager.activeNetwork)
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
    }

    override fun onStop() {
        appInForeground.value = false
        AppVisibility.visible = false
        WatchPairing.phoneBudgetOpen.value = false
        TandemWidgets.refresh(this)
        PhoneWatch.refresh(this)
        if (networkCallbackRegistered) {
            connectivityManager.unregisterNetworkCallback(networkCallback)
            networkCallbackRegistered = false
            syncSignalState.onActivityStopped()
        }
        super.onStop()
    }

    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>?,
        menu: Menu?,
        deviceId: Int,
    ) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        data?.addAll(keyboardShortcutGroups(KeyboardCommands.current))
    }
}

private const val MAX_SYSTEM_SPLASH_WAIT_MILLIS = 2_500L

private const val STALE_SHARED_FILE_MILLIS = 60L * 60 * 1000

internal const val ACTION_ADD_TRANSACTION = "app.tandemforactual.action.ADD_TRANSACTION"
internal const val EXTRA_WIDGET_ACCOUNT = "app.tandemforactual.extra.ACCOUNT"

internal fun appNightMode(
    isDark: Boolean,
    followsSystem: Boolean,
): Int =
    when {
        followsSystem -> UiModeManager.MODE_NIGHT_AUTO
        isDark -> UiModeManager.MODE_NIGHT_YES
        else -> UiModeManager.MODE_NIGHT_NO
    }

/** Scheduling, notification channel and permission work handed off the main thread, run one at a time in order. */
private val platformWork = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

/** Schemes of a statement opened with Tandem from a file manager or mail app, rather than a link into the app. */
private val FILE_SCHEMES = setOf("content", "file")
