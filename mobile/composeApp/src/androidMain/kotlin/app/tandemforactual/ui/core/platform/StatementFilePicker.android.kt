@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.tandemforactual.ui.core.BINARY_MIME_TYPE
import app.tandemforactual.ui.core.DEFAULT_STATEMENT_FILE_NAME
import app.tandemforactual.ui.core.INTUIT_QFX_MIME_TYPE
import app.tandemforactual.ui.core.MAX_BINARY_FILE_BYTES
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_BYTES
import app.tandemforactual.ui.core.OFX_MIME_TYPE
import app.tandemforactual.ui.core.QFX_MIME_TYPE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_file_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
@Suppress("ktlint:standard:function-naming")
internal actual fun rememberStatementFilePicker(
    binary: Boolean,
    onPicked: (PickedStatementFile) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onPickedState = rememberUpdatedState(onPicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val resolver = context.contentResolver
                scope.launch {
                    val file = withContext(Dispatchers.IO) { readStatementFile(resolver, uri, binary) }
                    withContext(Dispatchers.Main) { onPickedState.value(file) }
                }
            }
        }
    return remember(launcher, binary) { { launcher.launch(pickableMimeTypes(binary)) } }
}

/** File apps report a backup's type differently, so a [binary] pick offers every file and its content decides. */
internal fun pickableMimeTypes(binary: Boolean): Array<String> =
    if (binary) {
        arrayOf("*/*")
    } else {
        arrayOf("text/*", "application/json", BINARY_MIME_TYPE, OFX_MIME_TYPE, QFX_MIME_TYPE, INTUIT_QFX_MIME_TYPE)
    }

internal fun readStatementFile(
    resolver: android.content.ContentResolver,
    uri: android.net.Uri,
    binary: Boolean = false,
): PickedStatementFile {
    val name = resolver.displayName(uri) ?: DEFAULT_STATEMENT_FILE_NAME
    return try {
        val limit = if (binary) MAX_BINARY_FILE_BYTES else MAX_STATEMENT_IMPORT_BYTES
        val bytes =
            resolver.openInputStream(uri)?.use { it.readBoundedStatementBytes(limit) }
                ?: return PickedStatementFile(name, null, uiText(Res.string.accounts_import_file_unreadable))
        if (binary) PickedStatementFile(name, null, bytes = bytes) else PickedStatementFile(name, decodeStatementBytes(bytes))
    } catch (_: StatementFileTooLargeException) {
        PickedStatementFile(name, null, uiText(Res.string.accounts_import_too_large))
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        PickedStatementFile(name, null, uiText(Res.string.accounts_import_file_unreadable))
    }
}

private fun InputStream.readBoundedStatementBytes(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) throw StatementFileTooLargeException()
        output.write(buffer, 0, count)
    }
}

private class StatementFileTooLargeException : Exception()
