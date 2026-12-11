@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Opens the system folder picker for automatic backups, or null where automatic backups aren't supported yet. */
@Composable
internal expect fun rememberBackupFolderPicker(onPicked: (folder: String, label: String) -> Unit): (() -> Unit)?

/** Whether automatic backups are made only when the app opens or refreshes in the background, not on their own schedule. */
internal expect val backupsMadeWhenOpen: Boolean

/** Makes a due automatic backup and uploads a queued WebDAV copy, where no background worker does it already. */
internal expect suspend fun runDueAutomaticBackup()
