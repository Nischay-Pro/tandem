package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.DEFAULT_STATEMENT_FILE_NAME
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.platform.readStatementFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL

private val sharedStatementScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var sharedStatementJob: Job? = null

/**
 * A statement opened in Tandem from Files or Mail, or dropped on the window: Accounts opens and says it's reading,
 * then asks where it's imported. The newest file wins; one still being read is dropped.
 */
fun openSharedStatement(url: NSURL) {
    val path = url.path ?: return
    val filename = url.lastPathComponent ?: DEFAULT_STATEMENT_FILE_NAME
    sharedStatementJob?.cancel()
    QuickActionEvents.readingStatement = true
    QuickActionEvents.open(QuickAction.ACCOUNTS)
    sharedStatementJob =
        sharedStatementScope.launch {
            val current = coroutineContext.job
            try {
                val file = withContext(Dispatchers.Default) { readWithAccess(url, path, filename) }
                QuickActionEvents.shareStatement(file)
            } finally {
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
