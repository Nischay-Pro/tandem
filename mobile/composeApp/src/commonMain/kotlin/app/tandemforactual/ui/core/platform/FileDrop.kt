package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.BINARY_MIME_TYPE
import app.tandemforactual.ui.core.CSV_EXTENSION
import app.tandemforactual.ui.core.CSV_MIME_TYPE
import app.tandemforactual.ui.core.INTUIT_QFX_MIME_TYPE
import app.tandemforactual.ui.core.OFX_MIME_TYPE
import app.tandemforactual.ui.core.PLAIN_TEXT_MIME_TYPE
import app.tandemforactual.ui.core.QFX_MIME_TYPE
import app.tandemforactual.ui.core.QIF_EXTENSION
import app.tandemforactual.ui.core.XLSX_MIME_TYPE

private val STATEMENT_EXTENSIONS = setOf(CSV_EXTENSION, "tsv", "ofx", "qfx", QIF_EXTENSION, "xlsx", "xml")
private val STATEMENT_MIME_TYPES =
    setOf(
        CSV_MIME_TYPE,
        "text/comma-separated-values",
        "text/tab-separated-values",
        "application/csv",
        "application/ofx",
        OFX_MIME_TYPE,
        QFX_MIME_TYPE,
        INTUIT_QFX_MIME_TYPE,
        "application/qif",
        "application/x-qif",
        XLSX_MIME_TYPE,
        "application/xml",
        "text/xml",
    )
private val UNTYPED_MIME_TYPES = setOf(BINARY_MIME_TYPE, PLAIN_TEXT_MIME_TYPE)

/** Whether [name] ends like a statement: CSV, TSV, OFX, QFX, QIF, Excel or CAMT XML. */
internal fun isStatementFileName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in STATEMENT_EXTENSIONS

/** A photo goes to the receipt reader and a statement file to the statement import; anything else is refused. */
internal fun droppedFileKind(
    mimeType: String?,
    name: String?,
): DroppedFileKind? {
    val mime =
        mimeType
            ?.lowercase()
            ?.substringBefore(';')
            ?.trim()
            .orEmpty()
    return when {
        mime.startsWith("image/") -> DroppedFileKind.IMAGE
        isStatementFileName(name.orEmpty()) || mime in STATEMENT_MIME_TYPES -> DroppedFileKind.STATEMENT
        else -> null
    }
}

/** Whether a drag carrying [mimeType] might hold a file of a kind the target takes, before its name is known. */
internal fun mayAcceptDrop(
    mimeType: String,
    statements: Boolean,
    images: Boolean,
): Boolean {
    val mime = mimeType.lowercase()
    return when {
        mime.startsWith("image/") -> images
        mime in STATEMENT_MIME_TYPES || mime in UNTYPED_MIME_TYPES -> statements
        else -> false
    }
}

/**
 * Takes files dragged in from another app, tinting the target while one is over it: statements go to [onStatement] and
 * photos to [onImage] as a reference the receipt reader can open. A null callback turns that kind off.
 */
@Composable
internal expect fun rememberFileDropTarget(
    onStatement: ((PickedStatementFile) -> Unit)?,
    onImage: ((String) -> Unit)?,
): Modifier
