@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.sqlite.SQLiteException
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.platform.backupsMadeWhenOpen
import app.tandemforactual.ui.core.platform.rememberBackupFolderPicker
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.WebDavFolderSetup
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_choose_folder
import app.tandemforactual.ui.generated.resources.backup_interval_daily
import app.tandemforactual.ui.generated.resources.backup_interval_monthly
import app.tandemforactual.ui.generated.resources.backup_interval_three_days
import app.tandemforactual.ui.generated.resources.backup_interval_weekly
import app.tandemforactual.ui.generated.resources.backup_made_when_open
import app.tandemforactual.ui.generated.resources.backup_network_any
import app.tandemforactual.ui.generated.resources.backup_network_metered_note
import app.tandemforactual.ui.generated.resources.backup_network_title
import app.tandemforactual.ui.generated.resources.backup_network_webdav
import app.tandemforactual.ui.generated.resources.backup_network_wifi
import app.tandemforactual.ui.generated.resources.backup_save_to
import app.tandemforactual.ui.generated.resources.backup_schedule_title
import app.tandemforactual.ui.generated.resources.backup_schedule_where
import app.tandemforactual.ui.generated.resources.backup_webdav_not_set_up
import app.tandemforactual.ui.generated.resources.backup_webdav_upload
import app.tandemforactual.ui.generated.resources.session_backup_summary_off
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wifi
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val BACKUP_INTERVALS =
    listOf(
        24 to Res.string.backup_interval_daily,
        72 to Res.string.backup_interval_three_days,
        168 to Res.string.backup_interval_weekly,
        720 to Res.string.backup_interval_monthly,
    )

internal fun backupIntervalLabel(settings: AutomaticBackupSettings): StringResource =
    if (!settings.enabled) {
        Res.string.session_backup_summary_off
    } else {
        BACKUP_INTERVALS.firstOrNull { it.first == settings.intervalHours }?.second ?: Res.string.backup_interval_daily
    }

internal fun backupNetworkLabel(network: SyncNetwork): StringResource =
    if (network == SyncNetwork.WIFI) Res.string.backup_network_wifi else Res.string.backup_network_any

private enum class BackupChoice { SCHEDULE, NETWORK }

/**
 * How often backups run in the background, where they go, and which networks WebDAV uploads use; folder backups need
 * none. The rows after the schedule show only while it's on. Where backups wait for the app to open, the section says so.
 */
@Composable
internal fun AutomaticBackupsSection(
    state: AppState,
    preferences: AppPreferencesStore?,
    encryption: BackupEncryption,
) {
    val settings = state.automaticBackup
    val update = { change: (AutomaticBackupSettings) -> AutomaticBackupSettings -> state.automaticBackup = change(state.automaticBackup) }
    val pickFolder = rememberBackupFolderPicker { folder, label -> update { it.copy(folder = folder, folderLabel = label) } }
    val secrets = LocalBackupSecrets.current
    var choosing by remember { mutableStateOf<BackupChoice?>(null) }
    var settingWebDav by remember { mutableStateOf(false) }
    FollowBackupStatus(state, preferences)
    SectionCard(stringResource(Res.string.backup_automatic_section)) {
        ListRow(
            stringResource(Res.string.backup_schedule_title),
            stringResource(backupIntervalLabel(settings)),
            leading = RowLeading.Icon(Lucide.CalendarClock),
            onClick = { choosing = BackupChoice.SCHEDULE },
        )
        AnimatedReveal(visible = settings.enabled) {
            Column {
                DividerLine()
                ListRow(
                    stringResource(Res.string.backup_save_to),
                    settings.folderLabel ?: stringResource(Res.string.backup_choose_folder),
                    leading = RowLeading.Icon(Lucide.FolderOpen),
                    onClick = pickFolder,
                )
                DividerLine()
                WebDavRows(settings, onWebDav = if (secrets != null) ({ settingWebDav = true }) else null) {
                    choosing = BackupChoice.NETWORK
                }
                if (backupsMadeWhenOpen) {
                    DividerLine()
                    ListRow(
                        stringResource(Res.string.backup_made_when_open),
                        leading = RowLeading.Icon(Lucide.Info),
                        options = ListRowOptions(showChevron = false),
                    )
                }
            }
        }
    }
    val schedule = { hours: Int? ->
        choosing = null
        val turnOn = {
            update { it.copy(enabled = true, intervalHours = hours ?: it.intervalHours) }
            if (settings.folder == null && settings.webDavUrl == null) pickFolder?.invoke()
        }
        when {
            hours == null -> update { it.copy(enabled = false) }
            encryption.ready -> turnOn()
            else -> encryption.askForPassphrase(turnOn)
        }
    }
    ScheduleChoice(choosing == BackupChoice.SCHEDULE, settings, onDismiss = { choosing = null }, onChoose = schedule)
    NetworkChoice(choosing == BackupChoice.NETWORK, settings.network, onDismiss = { choosing = null }) { network ->
        choosing = null
        update { it.copy(network = network) }
    }
    WebDavFolderSetup(settingWebDav, settings, secrets, removable = true, onClose = { settingWebDav = false }, update = update)
}

@Composable
private fun ScheduleChoice(
    visible: Boolean,
    settings: AutomaticBackupSettings,
    onDismiss: () -> Unit,
    onChoose: (Int?) -> Unit,
) {
    BackupChoiceDialog(visible, stringResource(Res.string.backup_schedule_title), onDismiss) {
        InlineMessage(stringResource(Res.string.backup_schedule_where), InlineMessageKind.INFO)
        ChoiceRow(stringResource(Res.string.session_backup_summary_off), selected = !settings.enabled) { onChoose(null) }
        BACKUP_INTERVALS.forEach { (hours, label) ->
            ChoiceRow(stringResource(label), selected = settings.enabled && settings.intervalHours == hours) { onChoose(hours) }
        }
    }
}

@Composable
private fun NetworkChoice(
    visible: Boolean,
    network: SyncNetwork,
    onDismiss: () -> Unit,
    onChoose: (SyncNetwork) -> Unit,
) {
    BackupChoiceDialog(visible, stringResource(Res.string.backup_network_title), onDismiss) {
        ChoiceRow(
            stringResource(backupNetworkLabel(SyncNetwork.WIFI)),
            stringResource(Res.string.backup_network_metered_note),
            selected = network == SyncNetwork.WIFI,
        ) { onChoose(SyncNetwork.WIFI) }
        ChoiceRow(stringResource(backupNetworkLabel(SyncNetwork.ANY)), selected = network != SyncNetwork.WIFI) { onChoose(SyncNetwork.ANY) }
    }
}

@Composable
private fun BackupChoiceDialog(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    choices: @Composable () -> Unit,
) {
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(header = { TandemModalHeader(title, onClose = onDismiss) }) { choices() }
    }
}

@Composable
private fun WebDavRows(
    settings: AutomaticBackupSettings,
    onWebDav: (() -> Unit)?,
    onNetwork: () -> Unit,
) {
    ListRow(
        stringResource(Res.string.backup_webdav_upload),
        settings.webDavUrl ?: stringResource(Res.string.backup_webdav_not_set_up),
        leading = RowLeading.Icon(Lucide.Cloud),
        onClick = onWebDav,
    )
    DividerLine()
    ListRow(
        stringResource(Res.string.backup_network_title),
        stringResource(Res.string.backup_network_webdav, stringResource(backupNetworkLabel(settings.network))),
        leading = RowLeading.Icon(Lucide.Wifi),
        onClick = onNetwork,
    )
}

/** Keeps the shown backup status in step with what the background check stores, until the store goes away. */
@Composable
private fun FollowBackupStatus(
    state: AppState,
    preferences: AppPreferencesStore?,
) {
    LaunchedEffect(preferences) {
        try {
            preferences?.observe(AutomaticBackupResult.STATUS_KEYS)?.collect(state::restoreAutomaticBackupStatus)
        } catch (error: CancellationException) {
            throw error
        } catch (_: SQLiteException) {
            return@LaunchedEffect
        } catch (_: IllegalStateException) {
            return@LaunchedEffect
        }
    }
}
