package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.platform.readStatementFile

/** A statement opened in Tandem from Files or Mail: it opens Accounts to choose where it's imported, like a shared one. */
fun openSharedStatement(
    path: String,
    filename: String,
) {
    QuickActionEvents.shareStatement(readStatementFile(path, filename, binary = false))
}
