package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.platform.isStatementFileName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_damaged
import app.tandemforactual.ui.generated.resources.accounts_import_pdf
import app.tandemforactual.ui.generated.resources.accounts_import_unknown_format

internal enum class StatementFormat {
    DELIMITED,
    QIF,
    OFX,
    CAMT,
}

private val ofxMarker = Regex("(?i)OFXHEADER\\s*:|<\\?OFX|<OFX>|<STMTTRN>")
private val camtMarker = Regex("<(?:[A-Za-z0-9_.-]+:)?(?:Ntry|BkToCstmr[A-Za-z]+)[\\s/>]")
private val qifHeader = Regex("(?i)^!(?:Type|Account|Option|Clear)\\b")

/** How to read [contents]. A file that isn’t text is refused: as unreadable when [filename] says it’s a statement. */
internal fun detectStatementFormat(
    contents: String,
    filename: String = "",
    spreadsheet: Boolean = false,
): StatementFormat {
    // A sheet's cells are only ever columns, whatever text they hold.
    if (spreadsheet) return StatementFormat.DELIMITED
    val content = contents.removePrefix("\uFEFF").trimStart()
    if (content.startsWith("%PDF")) {
        throw StatementImportParseException(Res.string.accounts_import_pdf)
    }
    if (content.take(BINARY_SAMPLE_CHARS).any { it == '\u0000' || (it < ' ' && it !in "\t\r\n\u000C") }) {
        throw StatementImportParseException(
            if (isStatementFileName(filename)) Res.string.accounts_import_damaged else Res.string.accounts_import_unknown_format,
        )
    }
    return when {
        content.startsWith('<') && camtMarker.containsMatchIn(content) -> StatementFormat.CAMT
        ofxMarker.containsMatchIn(content.take(OFX_SAMPLE_CHARS)) -> StatementFormat.OFX
        looksLikeQif(content) -> StatementFormat.QIF
        else -> StatementFormat.DELIMITED
    }
}

private fun looksLikeQif(content: String): Boolean {
    val lines =
        content
            .lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .take(QIF_SAMPLE_LINES)
            .toList()
    if (lines.firstOrNull()?.let(qifHeader::containsMatchIn) == true) return true
    return lines.any { it == "^" } &&
        lines.any { it.startsWith('D') && it.length > 1 } &&
        lines.any { (it.startsWith('T') || it.startsWith('U')) && it.length > 1 }
}

private const val BINARY_SAMPLE_CHARS = 2_048
private const val OFX_SAMPLE_CHARS = 65_536
private const val QIF_SAMPLE_LINES = 200
