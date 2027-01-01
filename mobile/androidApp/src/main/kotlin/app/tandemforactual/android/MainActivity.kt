package app.tandemforactual.android

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyboardShortcutGroup
import android.view.Menu
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import app.tandemforactual.android.watch.PhoneWatch
import app.tandemforactual.data.database.DatabaseProblem
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.databaseProblem
import app.tandemforactual.data.database.keepDatabaseAside
import app.tandemforactual.ui.app.DatabaseProblemScreen
import app.tandemforactual.ui.app.KeyboardCommands
import app.tandemforactual.ui.app.TandemApp
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.app.separatingVerticalHinge
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.ui.design.theme.TabletopFold
import kotlinx.coroutines.Dispatchers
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
            notificationPermissionEnabled = granted && BudgetSystemNotifications.notificationsEnabled(this)
            val blocked =
                !granted &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            if (blocked && openSettingsIfBlocked) openNotificationSettings()
            openSettingsIfBlocked = false
        }
    private val appResumeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val presence = AppPresence(onScreen = false)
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
        warmUpOffMainThread(deviceCredentialStore)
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
        val path = getDatabasePath("tandem.db").path
        val problem = databaseProblem(path)
        if (problem == null) {
            showApp(TandemProcess.database(applicationContext))
        } else {
            showDatabaseProblem(problem, path)
        }
    }

    private fun showDatabaseProblem(
        problem: DatabaseProblem,
        path: String,
    ) {
        appStartupComplete = true
        setContent {
            DatabaseProblemScreen(
                problem,
                onStartFresh = {
                    keepDatabaseAside(path)
                    recreate()
                },
            )
        }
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
            ProvideDeviceServices(applicationContext, lanAccess) {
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
                    onRequestNotificationPermission = { askForNotifications(openSettingsIfBlocked = false) },
                    onOpenNotificationSettings = { openNotificationSettings() },
                    notificationPermissionEnabled = notificationPermissionEnabled,
                    onToggleNotificationPermission = { enabled ->
                        if (enabled) askForNotifications(openSettingsIfBlocked = true) else openNotificationSettings()
                    },
                    onStartupComplete = { appStartupComplete = true },
                    savedServerStore = remember { AndroidDeviceCredentialStore(applicationContext, SAVED_SERVERS_STORE) },
                    appResumeEvents = appResumeEvents,
                    presence = presence,
                    networkRestoredEvents = networkRestoredEvents,
                    deviceAuthenticator = deviceAuthenticator,
                    encryptedBudgetVault = encryptedBudgetVault,
                    currentNetwork = currentNetwork,
                    crashReports = crashReports,
                    onShareText = { text -> shareCrashReport(text) },
                    windowHinge = windowHinge,
                    tabletopFold = tabletopFold,
                    screenshotScript = screenshotScript(),
                    postLocalAlert = { BudgetSystemNotifications.post(applicationContext, it) },
                    openSignInPage = signInBrowser::open,
                    onAppSwitcherPrivacyChanged = ::updateAppSwitcherPrivacy,
                    onSystemAppearanceChanged = ::updateAppNightMode,
                    onBudgetOwnerChanged = { clearShownBudget(applicationContext) },
                    onBudgetClosed = { cancelBudgetAlerts(applicationContext) },
                    deviceErasure = remember { AndroidDeviceErasure(applicationContext) },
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleQuickAction(intent)
    }

    private fun askForNotifications(openSettingsIfBlocked: Boolean) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasRuntimeNotificationPermission()
        if (granted) {
            notificationPermissionEnabled = BudgetSystemNotifications.notificationsEnabled(this)
            if (!notificationPermissionEnabled && openSettingsIfBlocked) openNotificationSettings()
            return
        }
        this.openSettingsIfBlocked = openSettingsIfBlocked
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onResume() {
        super.onResume()
        platformWork.launch {
            val enabled = hasNotificationPermission()
            withContext(Dispatchers.Main) { notificationPermissionEnabled = enabled }
        }
        if (syncSignalState.onActivityResumed()) appResumeEvents.tryEmit(Unit)
    }

    override fun onStart() {
        super.onStart()
        presence.update(onScreen = true)
        AppVisibility.visible = true
        PhoneWatch.checkPairing(this)
        if (!networkCallbackRegistered) {
            syncSignalState.onNetworkStarted(connectivityManager.activeNetwork)
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
    }

    override fun onStop() {
        presence.update(onScreen = false)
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
