package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.SyncNetwork

/** When the budget syncs and backs up on its own, and what widgets may show, saved with the app's settings. */
internal interface SyncSettings {
    var syncOnOpen: Boolean
    var backgroundSyncEnabled: Boolean
    var encryptedWidgetAmounts: Boolean
    var automaticBackup: AutomaticBackupSettings

    /** When an automatic backup last reached a destination, as the background task recorded it. */
    var automaticBackupLastRun: Long?
    var automaticBackupResult: AutomaticBackupResult?
    var syncNetwork: SyncNetwork
    var hasCompletedSyncOnboarding: Boolean

    fun restoreAutomaticBackupStatus(saved: Map<String, String>) {
        automaticBackupLastRun = saved[AutomaticBackupSettings.LAST_RUN]?.toLongOrNull()
        automaticBackupResult = AutomaticBackupResult.decode(saved[AutomaticBackupResult.KEY])
    }
}

internal class SyncSettingsState : SyncSettings {
    override var syncOnOpen by mutableStateOf(true)
    override var backgroundSyncEnabled by mutableStateOf(false)
    override var encryptedWidgetAmounts by mutableStateOf(false)
    override var automaticBackup by mutableStateOf(AutomaticBackupSettings())
    override var automaticBackupLastRun by mutableStateOf<Long?>(null)
    override var automaticBackupResult by mutableStateOf<AutomaticBackupResult?>(null)
    override var syncNetwork by mutableStateOf(SyncNetwork.ANY)
    override var hasCompletedSyncOnboarding by mutableStateOf(false)
}

internal fun SyncSettings.syncPreferences(): Map<String, String> =
    mapOf(
        "syncOnOpen" to syncOnOpen.toString(),
        "backgroundSyncEnabled" to backgroundSyncEnabled.toString(),
        "encryptedWidgetAmounts" to encryptedWidgetAmounts.toString(),
        "syncNetwork" to syncNetwork.name,
        "hasCompletedSyncOnboarding" to hasCompletedSyncOnboarding.toString(),
    ) + automaticBackup.toPreferences()

internal fun SyncSettings.restoreSyncSettings(saved: Map<String, String>) {
    syncOnOpen = saved["syncOnOpen"]?.toBooleanStrictOrNull() ?: syncOnOpen
    backgroundSyncEnabled = saved["backgroundSyncEnabled"]?.toBooleanStrictOrNull() ?: backgroundSyncEnabled
    encryptedWidgetAmounts = saved["encryptedWidgetAmounts"]?.toBooleanStrictOrNull() ?: encryptedWidgetAmounts
    automaticBackup = AutomaticBackupSettings.from(saved)
    restoreAutomaticBackupStatus(saved)
    syncNetwork = SyncNetwork.restore(saved["syncNetwork"], saved["syncOnWifi"]?.toBooleanStrictOrNull()) ?: syncNetwork
    hasCompletedSyncOnboarding = saved["hasCompletedSyncOnboarding"]?.toBooleanStrictOrNull() ?: hasCompletedSyncOnboarding
}
