package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_csv_unfinished_quote

internal fun parseCsvRows(
    content: String,
    delimiter: Char,
    strict: Boolean = true,
): List<List<String>> {
    val reader = CsvRowsReader(content, delimiter)
    reader.read()
    if (reader.quoted && strict) throw StatementImportParseException(Res.string.accounts_import_csv_unfinished_quote)
    return reader.rows
}

private class CsvRowsReader(
    private val content: String,
    private val delimiter: Char,
) {
    val rows = mutableListOf<List<String>>()
    private val row = mutableListOf<String>()
    private val cell = StringBuilder()
    var quoted = false
        private set
    private var index = 0

    fun read() {
        while (index < content.length) {
            val char = content[index]
            if (quoted) readQuoted(char) else readUnquoted(char)
            index++
        }
        row += cell.toString().trim()
        if (row.any(String::isNotBlank)) rows += row.toList()
    }

    private fun readQuoted(char: Char) {
        when {
            char == '"' && content.getOrNull(index + 1) == '"' -> {
                cell.append('"')
                index++
            }

            char == '"' -> {
                quoted = false
            }

            else -> {
                cell.append(char)
            }
        }
    }

    private fun readUnquoted(char: Char) {
        when {
            char == '"' && cell.isBlank() -> {
                quoted = true
            }

            char == delimiter -> {
                endCell()
            }

            char == '\n' || char == '\r' -> {
                endCell()
                rows += row.toList()
                row.clear()
                if (char == '\r' && content.getOrNull(index + 1) == '\n') index++
            }

            else -> {
                cell.append(char)
            }
        }
    }

    private fun endCell() {
        row += cell.toString().trim()
        cell.clear()
    }
}
