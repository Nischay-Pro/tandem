package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.platform.loadStatementFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val sharedStatementScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/**
 * A statement opened in Tandem from Files or Mail: it opens Accounts to choose where it's imported, like a shared one.
 * The file is read while the caller still has access to it; copying and decoding run off the main thread.
 */
fun openSharedStatement(
    path: String,
    filename: String,
) {
    val loaded = loadStatementFile(path, filename, binary = false)
    sharedStatementScope.launch {
        QuickActionEvents.shareStatement(withContext(Dispatchers.Default) { loaded.toPickedFile() })
    }
}
