package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_csv_no_header

internal data class StatementCsvStructure(
    val delimiter: Char,
    val rows: List<List<String>>,
    val headerIndex: Int?,
    val dataStart: Int,
    val dataEnd: Int = rows.size,
) {
    val header: List<String>
        get() =
            headerIndex?.let(rows::get)
                ?: List(dataRows.maxOfOrNull { it.value.size } ?: 0) { "Column ${it + 1}" }

    val dataRows: List<IndexedValue<List<String>>>
        get() = rows.withIndex().toList().subList(dataStart, dataEnd)
}

internal fun readStatementCsvStructure(
    content: String,
    spreadsheet: Boolean = false,
): StatementCsvStructure {
    val delimiter = if (spreadsheet) ',' else detectCsvDelimiter(content)
    val rows = parseCsvRows(content, delimiter).filter { row -> row.any(String::isNotBlank) }
    if (rows.isEmpty()) throw StatementImportParseException(Res.string.accounts_import_csv_no_header)
    val transactionRows = rows.indices.filter { looksLikeTransactionRow(rows[it]) }
    if (transactionRows.isEmpty()) return StatementCsvStructure(delimiter, rows, 0, 1)
    val width =
        transactionRows
            .groupingBy { rows[it].size }
            .eachCount()
            .maxBy { it.value }
            .key
    val firstTransaction = transactionRows.first { kotlin.math.abs(rows[it].size - width) <= 1 }
    val headerIndex =
        (firstTransaction - 1 downTo 0).firstOrNull { index ->
            rows[index].none(::looksLikeStatementDate) && rows[index].count(String::isNotBlank) >= 2
        }
    val dataStart = headerIndex?.plus(1) ?: (0..firstTransaction).first { index -> rows[index].any(::looksLikeStatementDate) }
    val footerStart =
        (transactionRows.last() + 1 until rows.size).firstOrNull { index ->
            (index until rows.size).all { rows[it].any(footerLabel::containsMatchIn) }
        } ?: rows.size
    return StatementCsvStructure(delimiter, rows, headerIndex, dataStart, footerStart)
}

private val footerLabel = Regex("(?i)^(?:totals?|sum|closing balance|opening balance|balance|summary|end of statement)\\b")
