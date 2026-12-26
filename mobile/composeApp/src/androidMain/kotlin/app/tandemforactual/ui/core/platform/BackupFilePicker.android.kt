@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.PickedBackup
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.asSource

@Composable
internal actual fun rememberBackupFilePicker(
    scratchDirectory: () -> String,
    onCopying: (CopyingBackup) -> Unit,
    onPicked: (PickedBackup) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onCopyingState = rememberUpdatedState(onCopying)
    val onPickedState = rememberUpdatedState(onPicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val resolver = context.contentResolver
                scope.launch {
                    var landed: PickedBackup? = null
                    var delivered = false
                    try {
                        withContext(Dispatchers.IO) {
                            landed = copyPickedBackup(resolver, uri, scratchDirectory(), onCopyingState.value) { !isActive }
                        }
                        delivered = true
                        onPickedState.value(checkNotNull(landed))
                    } finally {
                        if (!delivered) (landed as? PickedBackup.Copied)?.let { BackupArchive.discard(it.path) }
                    }
                }
            }
        }
    return remember(launcher) { { launcher.launch(pickableMimeTypes(binary = true)) } }
}

internal fun copyPickedBackup(
    resolver: ContentResolver,
    uri: Uri,
    scratchDirectory: String,
    onCopying: (CopyingBackup) -> Unit,
    leftTheScreen: () -> Boolean,
): PickedBackup =
    try {
        val size = resolver.declaredSize(uri)
        val copying = CopyingBackup(size).also(onCopying)
        var copied: PickedBackup = PickedBackup.Unreadable
        try {
            resolver.openInputStream(uri)?.use {
                copied =
                    BackupIntake.copy(
                        it.asSource(),
                        size,
                        scratchDirectory,
                        progress = { bytes -> copying.copied = bytes },
                        cancelled = { copying.cancelled || leftTheScreen() },
                    )
            }
        } catch (_: IOException) {
            // Closing the provider's stream after a good copy can fail; the copy is still whole.
        }
        if (copied is PickedBackup.Copied) {
            val name = resolver.displayName(uri)
            if (name != null) copied.copy(displayName = name) else copied
        } else {
            copied
        }
    } catch (_: SecurityException) {
        PickedBackup.Unreadable
    }

private fun ContentResolver.declaredSize(uri: Uri): Long? =
    try {
        query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0).takeIf { it >= 0 } else null
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SecurityException) {
        null
    }
