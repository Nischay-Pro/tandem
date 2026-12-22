package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.DEFAULT_STATEMENT_FILE_NAME
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.platform.readStatementFile
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_file_unreadable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

private val sharedStatementScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var sharedStatementJob: Job? = null

/**
 * A statement opened in Tandem from Files or Mail: Accounts opens and says it's reading, then asks where it's
 * imported. The newest file wins; one still being read is dropped.
 */
fun openSharedStatement(url: NSURL) {
    openStatement(url, url.lastPathComponent ?: DEFAULT_STATEMENT_FILE_NAME, temporaryCopy = false)
}

/** A statement dropped on the window, read from the app's own copy [file], which is deleted once it's read. */
fun openDroppedStatement(
    file: NSURL,
    filename: String,
) {
    openStatement(file, filename, temporaryCopy = true)
}

/** A dropped statement Tandem couldn't copy: Accounts says it can't be read. */
fun openUnreadableStatement(filename: String) {
    sharedStatementJob?.cancel()
    sharedStatementJob = null
    QuickActionEvents.readingStatement = false
    QuickActionEvents.shareStatement(PickedStatementFile(filename, null, uiText(Res.string.accounts_import_file_unreadable)))
}

@OptIn(ExperimentalForeignApi::class)
private fun openStatement(
    url: NSURL,
    filename: String,
    temporaryCopy: Boolean,
) {
    val path = url.path ?: return
    sharedStatementJob?.cancel()
    QuickActionEvents.readingStatement = true
    QuickActionEvents.open(QuickAction.ACCOUNTS)
    sharedStatementJob =
        sharedStatementScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val current = coroutineContext.job
            try {
                val file = withContext(Dispatchers.Default) { readWithAccess(url, path, filename) }
                QuickActionEvents.shareStatement(file)
            } finally {
                if (temporaryCopy) NSFileManager.defaultManager.removeItemAtPath(path, error = null)
                if (sharedStatementJob == current) {
                    sharedStatementJob = null
                    QuickActionEvents.readingStatement = false
                }
            }
        }
}

private fun readWithAccess(
    url: NSURL,
    path: String,
    filename: String,
): PickedStatementFile {
    val scoped = url.startAccessingSecurityScopedResource()
    return try {
        readStatementFile(path, filename, binary = false)
    } finally {
        if (scoped) url.stopAccessingSecurityScopedResource()
    }
}
