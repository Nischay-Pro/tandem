@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Opens the system folder picker for automatic backups, or null where automatic backups aren't supported yet. */
@Composable
internal expect fun rememberBackupFolderPicker(onPicked: (folder: String, label: String) -> Unit): (() -> Unit)?

/** Whether automatic backups can also go to a WebDAV server on this platform. */
internal expect val webDavBackupsSupported: Boolean

/** Makes a due automatic backup while the app is open, where no background worker does it already. */
internal expect suspend fun runDueAutomaticBackup()
