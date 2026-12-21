@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import app.tandemforactual.ui.core.DEFAULT_STATEMENT_FILE_NAME
import app.tandemforactual.ui.core.MAX_BINARY_FILE_BYTES
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_BYTES
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_file_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.posix.memcpy

@Composable
@Suppress("ktlint:standard:function-naming")
internal actual fun rememberStatementFilePicker(
    binary: Boolean,
    onPicked: (PickedStatementFile) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val onPickedState = rememberUpdatedState(onPicked)
    val delegate =
        remember {
            StatementDocumentPickerDelegate(scope, binary) { file -> onPickedState.value(file) }
        }
    return remember(delegate) {
        {
            val picker =
                UIDocumentPickerViewController(
                    forOpeningContentTypes = listOf(UTTypeData, UTTypePlainText),
                    asCopy = true,
                )
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private class StatementDocumentPickerDelegate(
    private val scope: CoroutineScope,
    private val binary: Boolean,
    private val onPicked: (PickedStatementFile) -> Unit,
) : NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val path = url.path ?: return
        val filename = url.lastPathComponent ?: DEFAULT_STATEMENT_FILE_NAME
        scope.launch {
            val file = withContext(Dispatchers.Default) { readStatementFile(path, filename, binary) }
            withContext(Dispatchers.Main) { onPicked(file) }
        }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = Unit
}

internal fun readStatementFile(
    path: String,
    filename: String,
    binary: Boolean,
): PickedStatementFile = loadStatementFile(path, filename, binary).toPickedFile()

/** A statement read from disk but not yet copied or decoded, so the slow part can run off the main thread. */
internal class LoadedStatementFile(
    private val filename: String,
    private val binary: Boolean,
    private val data: NSData?,
    private val problem: StringResource?,
) {
    fun toPickedFile(): PickedStatementFile {
        val bytes =
            data?.takeIf { problem == null }?.copyStatementBytes()
                ?: return PickedStatementFile(filename, null, uiText(problem ?: Res.string.accounts_import_file_unreadable))
        return if (binary) {
            PickedStatementFile(filename, null, bytes = bytes)
        } else {
            PickedStatementFile(filename, decodeStatementBytes(bytes))
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun loadStatementFile(
    path: String,
    filename: String,
    binary: Boolean,
): LoadedStatementFile {
    val limit = if (binary) MAX_BINARY_FILE_BYTES else MAX_STATEMENT_IMPORT_BYTES
    return try {
        val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)
        val fileSize = (attributes?.get(NSFileSize) as? NSNumber)?.longLongValue
        val sizeTooLarge = fileSize != null && fileSize > limit
        val data = if (sizeTooLarge) null else NSFileManager.defaultManager.contentsAtPath(path)
        when {
            sizeTooLarge || (data != null && data.length.toLong() > limit) -> {
                LoadedStatementFile(filename, binary, null, Res.string.accounts_import_too_large)
            }

            data == null -> {
                LoadedStatementFile(filename, binary, null, Res.string.accounts_import_file_unreadable)
            }

            else -> {
                LoadedStatementFile(filename, binary, data, null)
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        LoadedStatementFile(filename, binary, null, Res.string.accounts_import_file_unreadable)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.copyStatementBytes(): ByteArray {
    val count = length.toInt()
    val source = bytes
    if (count == 0 || source == null) return ByteArray(0)
    return ByteArray(count).apply { usePinned { pinned -> memcpy(pinned.addressOf(0), source, length) } }
}
