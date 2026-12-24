@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.PickedBackup
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject

@Composable
internal actual fun rememberBackupFilePicker(
    scratchDirectory: () -> String,
    onCopying: (CopyingBackup) -> Unit,
    onPicked: (PickedBackup) -> Unit,
): () -> Unit {
    val onPickedState = rememberUpdatedState(onPicked)
    val delegate = remember { BackupPickerDelegate(scratchDirectory) { onPickedState.value(it) } }
    return remember(delegate) {
        {
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

/** The system has already copied the file, so it is moved at once, before anything that could be left undone. */
private class BackupPickerDelegate(
    private val scratchDirectory: () -> String,
    private val onPicked: (PickedBackup) -> Unit,
) : NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val path = (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.path ?: return
        onPicked(BackupIntake.take(path, scratchDirectory()))
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = Unit
}
