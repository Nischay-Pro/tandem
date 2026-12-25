package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PickedBackup

/**
 * Picks a backup and brings it into [scratchDirectory] as a file, never into memory: the pick is a [PickedBackup], a
 * file for whoever receives it to delete, or the reason there is none. A pick that is cancelled gives nothing. While
 * the file is copied, [onCopying] gets its progress, and setting [CopyingBackup.cancelled] stops the copy.
 */
@Composable
internal expect fun rememberBackupFilePicker(
    scratchDirectory: () -> String,
    onCopying: (CopyingBackup) -> Unit,
    onPicked: (PickedBackup) -> Unit,
): () -> Unit

/** A backup being copied: [copied] of [total] bytes when the provider says how big it is. */
internal class CopyingBackup(
    val total: Long?,
) {
    var copied by mutableLongStateOf(0L)
    var cancelled by mutableStateOf(false)

    /** Small files are copied too fast to be worth showing; an unknown or large size, or a slow copy, is. */
    fun worthShowing(elapsedMillis: Long): Boolean = total == null || total >= SHOWN_FROM_BYTES || elapsedMillis >= SHOWN_AFTER_MILLIS

    companion object {
        const val SHOWN_FROM_BYTES = 8L shl 20
        const val SHOWN_AFTER_MILLIS = 300L
    }
}
