package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.BACKGROUND_SYNC_ENABLED_KEY
import app.tandemforactual.ui.core.CONNECTIONS_ASKED_KEY
import app.tandemforactual.ui.core.ENCRYPTED_WIDGET_AMOUNTS_KEY
import app.tandemforactual.ui.core.HAS_COMPLETED_SYNC_ONBOARDING_KEY
import app.tandemforactual.ui.core.SYNC_NETWORK_KEY
import app.tandemforactual.ui.core.SYNC_ON_OPEN_KEY
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.keptPasswordChanged
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** When the budget syncs and backs up on its own, and what widgets may show, saved with the app's settings. */
internal interface SyncSettings {
    var syncOnOpen: Boolean
    var backgroundSyncEnabled: Boolean

    /** Background sync was turned off because this device lost what it needs, not by the person; cleared once it's back on. */
    var backgroundSyncStopped: Boolean
    var encryptedWidgetAmounts: Boolean
    var automaticBackup: AutomaticBackupSettings

    /** When an automatic backup last reached a destination, as the background task recorded it. */
    var automaticBackupLastRun: Long?

    /** When the last backup was made, even if it is only queued for WebDAV, and where it went; see [AutomaticBackups.nextDue]. */
    var automaticBackupLastMade: Long?
    var automaticBackupLastDestination: String?
    var automaticBackupResult: AutomaticBackupResult?
    var syncNetwork: SyncNetwork
    var hasCompletedSyncOnboarding: Boolean

    /** The questions about connections to other services were answered or left once, so they are never asked again. */
    var connectionsAsked: Boolean

    /** Where this device syncs planning details; a device choice that never syncs. */
    var planningSyncBackend: PlanningSyncBackend

    /** The folder picked on this device for planning sync, as the platform stores it, and its name to show. */
    var planningSyncFolder: String?
    var planningSyncFolderLabel: String?

    /** Counts the person's planning sync choices, so each one syncs straight away; never saved. */
    var planningSyncChoices: Int

    /** Servers whose offer to turn on Tandem's extension service was answered, by [extensionSyncServerKey]. */
    var extensionSyncAnswered: Set<String>

    /** The Actual versions whose notice about being newer than Tandem was checked with was dismissed. */
    var dismissedActualVersions: Set<String>

    fun restoreAutomaticBackupStatus(saved: Map<String, String>) {
        automaticBackupLastRun = saved[AutomaticBackupSettings.LAST_RUN]?.toLongOrNull()
        automaticBackupLastMade = saved[AutomaticBackupSettings.LAST_MADE]?.toLongOrNull()
        automaticBackupLastDestination = saved[AutomaticBackupSettings.LAST_DESTINATION]
        automaticBackupResult = AutomaticBackupResult.decode(saved[AutomaticBackupResult.KEY])
    }
}

internal class SyncSettingsState : SyncSettings {
    override var syncOnOpen by mutableStateOf(true)
    private var backgroundSync by mutableStateOf(false)
    override var backgroundSyncEnabled: Boolean
        get() = backgroundSync
        set(value) {
            backgroundSync = value
            if (value) backgroundSyncStopped = false
        }
    override var backgroundSyncStopped by mutableStateOf(false)
    override var encryptedWidgetAmounts by mutableStateOf(false)
    override var automaticBackup by mutableStateOf(AutomaticBackupSettings())
    override var automaticBackupLastRun by mutableStateOf<Long?>(null)
    override var automaticBackupLastMade by mutableStateOf<Long?>(null)
    override var automaticBackupLastDestination by mutableStateOf<String?>(null)
    override var automaticBackupResult by mutableStateOf<AutomaticBackupResult?>(null)
    override var syncNetwork by mutableStateOf(SyncNetwork.ANY)
    override var hasCompletedSyncOnboarding by mutableStateOf(false)
    override var connectionsAsked by mutableStateOf(false)
    override var planningSyncBackend by mutableStateOf(PlanningSyncBackend.GATEWAY)
    override var planningSyncFolder by mutableStateOf<String?>(null)
    override var planningSyncFolderLabel by mutableStateOf<String?>(null)
    override var planningSyncChoices by mutableStateOf(0)
    override var extensionSyncAnswered by mutableStateOf<Set<String>>(emptySet())
    override var dismissedActualVersions by mutableStateOf<Set<String>>(emptySet())
}

internal fun SyncSettings.syncPreferences(): Map<String, String> =
    mapOf(
        SYNC_ON_OPEN_KEY to syncOnOpen.toString(),
        BACKGROUND_SYNC_ENABLED_KEY to backgroundSyncEnabled.toString(),
        "backgroundSyncStopped" to backgroundSyncStopped.toString(),
        ENCRYPTED_WIDGET_AMOUNTS_KEY to encryptedWidgetAmounts.toString(),
        SYNC_NETWORK_KEY to syncNetwork.name,
        HAS_COMPLETED_SYNC_ONBOARDING_KEY to hasCompletedSyncOnboarding.toString(),
        CONNECTIONS_ASKED_KEY to connectionsAsked.toString(),
        PlanningSyncBackend.KEY to planningSyncBackend.name,
        PlanningSyncBackend.FOLDER_KEY to planningSyncFolder.orEmpty(),
        PlanningSyncBackend.FOLDER_LABEL_KEY to planningSyncFolderLabel.orEmpty(),
        EXTENSION_SYNC_ANSWERED_KEY to extensionSyncAnswered.sorted().joinToString("\n"),
        DISMISSED_ACTUAL_VERSIONS_KEY to dismissedActualVersions.sorted().joinToString("\n"),
    ) + automaticBackup.toPreferences()

internal fun SyncSettings.restoreSyncSettings(saved: Map<String, String>) {
    syncOnOpen = saved[SYNC_ON_OPEN_KEY]?.toBooleanStrictOrNull() ?: syncOnOpen
    backgroundSyncEnabled = saved[BACKGROUND_SYNC_ENABLED_KEY]?.toBooleanStrictOrNull() ?: backgroundSyncEnabled
    backgroundSyncStopped = saved["backgroundSyncStopped"]?.toBooleanStrictOrNull() ?: backgroundSyncStopped
    encryptedWidgetAmounts = saved[ENCRYPTED_WIDGET_AMOUNTS_KEY]?.toBooleanStrictOrNull() ?: encryptedWidgetAmounts
    automaticBackup = AutomaticBackupSettings.from(saved)
    restoreAutomaticBackupStatus(saved)
    syncNetwork = SyncNetwork.restore(saved[SYNC_NETWORK_KEY]) ?: syncNetwork
    hasCompletedSyncOnboarding = saved[HAS_COMPLETED_SYNC_ONBOARDING_KEY]?.toBooleanStrictOrNull() ?: hasCompletedSyncOnboarding
    connectionsAsked = saved[CONNECTIONS_ASKED_KEY]?.toBooleanStrictOrNull() ?: connectionsAsked
    planningSyncBackend = PlanningSyncBackend.restore(saved[PlanningSyncBackend.KEY]) ?: planningSyncBackend
    planningSyncFolder = saved[PlanningSyncBackend.FOLDER_KEY]?.takeIf(String::isNotBlank)
    planningSyncFolderLabel = saved[PlanningSyncBackend.FOLDER_LABEL_KEY]?.takeIf(String::isNotBlank)
    extensionSyncAnswered = saved.savedLines(EXTENSION_SYNC_ANSWERED_KEY)
    dismissedActualVersions = saved.savedLines(DISMISSED_ACTUAL_VERSIONS_KEY)
}

private fun Map<String, String>.savedLines(key: String): Set<String> =
    this[key]
        ?.lines()
        ?.filter(String::isNotBlank)
        ?.toSet()
        .orEmpty()

private const val EXTENSION_SYNC_ANSWERED_KEY = "extensionSyncAnswered"
private const val DISMISSED_ACTUAL_VERSIONS_KEY = "dismissedActualVersions"

/** Turns background sync off for a reason the person didn't choose, so Sync settings can say why. */
internal fun SyncSettings.stopBackgroundSync() {
    backgroundSyncEnabled = false
    backgroundSyncStopped = true
}

/** After an unlock proves [password], forgets a kept one that no longer matches and stops background sync. */
internal suspend fun SyncSettings.forgetChangedBackgroundPassword(
    store: DeviceCredentialStore?,
    budgetId: String,
    password: String,
) {
    if (withContext(Dispatchers.Default) { keptPasswordChanged(store, budgetId, password) }) stopBackgroundSync()
}
