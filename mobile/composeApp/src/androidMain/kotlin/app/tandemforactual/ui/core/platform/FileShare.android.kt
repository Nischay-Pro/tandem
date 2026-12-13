package app.tandemforactual.ui.core.platform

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
        { name, mimeType, contents ->
            scope.launch {
                val file =
                    withContext(Dispatchers.IO) {
                        val folder = File(context.cacheDir, "exports").apply { mkdirs() }
                        folder.listFiles()?.forEach(File::delete)
                        File(folder, File(name).name).apply { writeBytes(contents) }
                    }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipts", file)
                val send =
                    Intent(Intent.ACTION_SEND)
                        .setType(mimeType)
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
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
