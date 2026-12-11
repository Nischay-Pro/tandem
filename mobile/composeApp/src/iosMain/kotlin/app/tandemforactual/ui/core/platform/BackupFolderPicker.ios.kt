@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.tandemforactual.ui.core.session.runAutomaticBackup
import kotlin.time.Clock
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.darwin.NSObject

/** Picks a folder in Files, iCloud Drive included, and keeps a bookmark to it so backups can be saved there later. */
@Composable
internal actual fun rememberBackupFolderPicker(onPicked: (folder: String, label: String) -> Unit): (() -> Unit)? {
    val onPickedState = rememberUpdatedState(onPicked)
    val delegate = remember { BackupFolderPickerDelegate { folder, label -> onPickedState.value(folder, label) } }
    return remember(delegate) {
        {
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder), asCopy = false)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private class BackupFolderPickerDelegate(
    private val onPicked: (String, String) -> Unit,
) : NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val location = IosBackupFolder.locationFor(url) ?: return
        onPicked(location, url.lastPathComponent ?: "Selected folder")
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = Unit
}

internal actual val backupsMadeWhenOpen: Boolean = true

internal actual suspend fun runDueAutomaticBackup() {
    runAutomaticBackup(iosTandemDatabase, IosAutomaticBackupPlatform(), Clock.System.now().toEpochMilliseconds())
    uploadQueuedIosWebDavBackup()
}
