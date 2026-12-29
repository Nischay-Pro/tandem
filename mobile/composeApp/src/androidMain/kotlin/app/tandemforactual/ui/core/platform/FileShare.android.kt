package app.tandemforactual.ui.core.platform

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import app.tandemforactual.ui.core.PLAIN_TEXT_MIME_TYPE
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberFileSharer(): (name: String, mimeType: String, contents: ByteArray) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) {
        { name, mimeType, contents -> scope.launch { context.shareExport(name, mimeType, contents) } }
    }
}

@Composable
internal actual fun rememberFileHandOff(): suspend (name: String, mimeType: String, contents: ByteArray) -> Unit {
    val context = LocalContext.current
    return remember<suspend (String, String, ByteArray) -> Unit>(context) {
        { name, mimeType, contents -> context.shareExport(name, mimeType, contents) }
    }
}

private suspend fun Context.shareExport(
    name: String,
    mimeType: String,
    contents: ByteArray,
) {
    val file =
        withContext(Dispatchers.IO) {
            val folder = File(cacheDir, "exports").apply { mkdirs() }
            folder.listFiles()?.forEach(File::delete)
            File(folder, File(name).name).also { file ->
                runCatching { file.writeBytes(contents) }.onFailure { file.delete() }.getOrThrow()
            }
        }
    val uri = FileProvider.getUriForFile(this, "$packageName.receipts", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
internal actual fun rememberTextSharer(): (text: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text ->
            val send = Intent(Intent.ACTION_SEND).setType(PLAIN_TEXT_MIME_TYPE).putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
