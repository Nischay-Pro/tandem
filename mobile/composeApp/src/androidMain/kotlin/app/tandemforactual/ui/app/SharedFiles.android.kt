package app.tandemforactual.ui.app

import android.content.Context
import android.net.Uri
import app.tandemforactual.ui.core.platform.DroppedFileKind
import app.tandemforactual.ui.core.platform.displayName
import app.tandemforactual.ui.core.platform.droppedFileKind
import app.tandemforactual.ui.core.platform.isSharedFromAnotherApp
import app.tandemforactual.ui.core.platform.readStatementFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Takes a file shared into Tandem: a photo, PDF or saved order email opens a new transaction filled from the receipt,
 * and a statement opens Accounts to choose where it's imported. Returns false for files Tandem doesn't read.
 */
fun receiveSharedFile(
    context: Context,
    uri: Uri,
    mimeType: String?,
    scope: CoroutineScope,
): Boolean {
    if (!isSharedFromAnotherApp(uri.scheme, uri.authority, context.packageName)) return false
    val resolver = context.contentResolver
    val type = mimeType ?: resolver.getType(uri)
    val name = resolver.displayName(uri)
    return when (droppedFileKind(type, name)) {
        DroppedFileKind.IMAGE -> {
            QuickActionEvents.shareReceiptPhoto(uri.toString())
            true
        }

        DroppedFileKind.STATEMENT -> {
            scope.launch { QuickActionEvents.shareStatement(withContext(Dispatchers.IO) { readStatementFile(resolver, uri) }) }
            true
        }

        null -> {
            val document = sharedDocumentKind(type, name) ?: return false
            receiveSharedDocument(context, uri, document, scope)
            true
        }
    }
}
