package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_csv_amount_column
import app.tandemforactual.ui.generated.resources.accounts_import_csv_date_column
import app.tandemforactual.ui.generated.resources.accounts_import_row_zero_skipped
import kotlin.math.abs
import kotlin.math.floor

internal fun looksLikeTransactionRow(row: List<String>): Boolean {
    val dateIndex = row.indexOfFirst(::looksLikeStatementDate)
    return dateIndex >= 0 && row.withIndex().any { (index, cell) -> index != dateIndex && looksLikeStatementAmount(cell) }
}

internal fun looksLikeStatementDate(cell: String): Boolean =
    cell.any(Char::isDigit) &&
        StatementDateOrder.entries.any { order -> runCatching { parseStatementDate(cell, order) }.isSuccess }

internal fun looksLikeStatementAmount(cell: String): Boolean =
    cell.any(Char::isDigit) &&
        !looksLikeStatementDate(cell) &&
        listOf(COMMA_DOT_NUMBER_FORMAT, DOT_COMMA_NUMBER_FORMAT).any { format -> runCatching { parseMoney(cell, 2, format) }.isSuccess }

private val CSV_DELIMITERS = listOf(',', ';', '\t', '|')

/** The delimiter that splits the most rows into the same number of columns. */
internal fun detectCsvDelimiter(content: String): Char {
    val sample =
        content
            .lineSequence()
            .filter(String::isNotBlank)
            .take(DELIMITER_SAMPLE_LINES)
            .joinToString("\n")
    return CSV_DELIMITERS.maxBy { delimiter ->
        val widths = parseCsvRows(sample, delimiter, strict = false).map { it.size }.filter { it > 1 }
        val modal = widths.groupingBy { it }.eachCount().maxByOrNull { it.value } ?: return@maxBy 0
        modal.value * modal.key
    }
}

private const val DELIMITER_SAMPLE_LINES = 60

internal fun parseCsv(
    content: String,
    dateOrder: StatementDateOrder,
    currencyFractionDigits: Int,
    numberFormat: String?,
    csvMapping: StatementCsvColumnMapping?,
    spreadsheet: Boolean = false,
): StatementParseResult {
    val structure = readStatementCsvStructure(content, spreadsheet)
    val columns = resolveCsvColumns(structure.header, csvMapping ?: suggestedCsvMapping(structure))
    var skipped = 0
    var firstSkippedReason: UiText? = null
    val ids = StatementImportIds()
    val dataRows = structure.dataRows
    val fileDateOrder = statementDateOrderFor(dataRows.map { it.value.cell(columns.date) }, dateOrder)
    val parsed =
        dataRows.mapNotNull { (index, row) ->
            val rowNumber = index + 1
            try {
                val date = parseStatementDate(row.cell(columns.date), fileDateOrder)
                val amount =
                    if (spreadsheet) {
                        // A number cell always has a decimal point, whatever the budget's number format.
                        csvRowAmount(row.map(::spreadsheetAmountText), columns, currencyFractionDigits, COMMA_DOT_NUMBER_FORMAT)
                    } else {
                        csvRowAmount(row, columns, currencyFractionDigits, numberFormat)
                    }
                if (amount == 0L) {
                    skipped++
                    if (firstSkippedReason == null) firstSkippedReason = uiText(Res.string.accounts_import_row_zero_skipped, rowNumber)
                    return@mapNotNull null
                }
                val payee = row.cell(columns.payee).ifBlank { "Imported transaction" }.take(200)
                StatementImportDraft(
                    date = date,
                    amountMinor = amount,
                    payeeName = payee,
                    notes = row.cell(columns.notes).take(500).ifBlank { null },
                    hashId = ids.next(date, amount, payee),
                    bankId = row.cell(columns.id).take(200).ifBlank { null },
                    rowNumber = rowNumber,
                )
            } catch (error: IllegalArgumentException) {
                skipped++
                if (firstSkippedReason == null) firstSkippedReason = statementImportRowFailure(rowNumber, error)
                null
            }
        }
    val bankIds = parsed.mapNotNull { it.bankId }
    val transactions = if (bankIds.size == bankIds.toSet().size) parsed else parsed.map { it.copy(bankId = null) }
    return StatementParseResult(transactions, skipped, firstSkippedReason, fileDateOrder)
}

private val longFraction = Regex("""^-?\d+\.\d{4,}$""")

/** A number cell with four or more decimals, such as a formula's result, rounded to the hundredths Actual stores. */
private fun spreadsheetAmountText(cell: String): String {
    if (!longFraction.matches(cell)) return cell
    val scaled = cell.toDoubleOrNull()?.times(HUNDREDTHS) ?: return cell
    if (!scaled.isFinite() || abs(scaled) >= Long.MAX_VALUE.toDouble()) return cell
    val hundredths = floor(scaled + ROUND_HALF).toLong()
    val size = abs(hundredths).toString().padStart(3, '0')
    return (if (hundredths < 0) "-" else "") + size.dropLast(2) + "." + size.takeLast(2)
}

private const val HUNDREDTHS = 100
private const val ROUND_HALF = 0.5

private class CsvColumns(
    val date: Int,
    val amount: Int?,
    val debit: Int?,
    val credit: Int?,
    val payee: Int?,
    val notes: Int?,
    val id: Int?,
    val type: Int?,
)

private val CSV_TYPE_COLUMNS = setOf("type", "transactiontype", "debitcredit", "creditdebit", "drcr", "crdr", "creditdebitindicator")

private fun resolveCsvColumns(
    header: List<String>,
    mapping: StatementCsvColumnMapping,
): CsvColumns {
    fun validColumn(index: Int?): Int? = index?.takeIf { it in header.indices }
    val dateColumn = validColumn(mapping.dateColumn)
    if (dateColumn == null) {
        throw StatementImportParseException(Res.string.accounts_import_csv_date_column)
    }
    val amountColumn = validColumn(mapping.amountColumn)
    val debitColumn = validColumn(mapping.debitColumn)
    val creditColumn = validColumn(mapping.creditColumn)
    if (amountColumn == null && debitColumn == null && creditColumn == null) {
        throw StatementImportParseException(Res.string.accounts_import_csv_amount_column)
    }
    val normalizedColumns = header.map(::normalizeColumn)
    return CsvColumns(
        date = dateColumn,
        amount = amountColumn,
        debit = debitColumn,
        credit = creditColumn,
        payee = validColumn(mapping.payeeColumn),
        notes = validColumn(mapping.notesColumn),
        id = validColumn(mapping.referenceColumn),
        type = normalizedColumns.indexOfFirst { it in CSV_TYPE_COLUMNS }.takeIf { it >= 0 },
    )
}

private fun csvRowAmount(
    row: List<String>,
    columns: CsvColumns,
    currencyFractionDigits: Int,
    numberFormat: String?,
): Long {
    val debit = parseOptionalMoney(row.cell(columns.debit), currencyFractionDigits, numberFormat)
    val credit = parseOptionalMoney(row.cell(columns.credit), currencyFractionDigits, numberFormat)
    if (debit != null || credit != null) return kotlin.math.abs(credit ?: 0L) - kotlin.math.abs(debit ?: 0L)
    val rawAmount = parseMoney(row.cell(columns.amount), currencyFractionDigits, numberFormat)
    val type = normalizeColumn(row.cell(columns.type))
    return when (type) {
        in CSV_OUTFLOW_TYPES -> -kotlin.math.abs(rawAmount)
        in CSV_INFLOW_TYPES -> kotlin.math.abs(rawAmount)
        else -> rawAmount
    }
}

private val CSV_OUTFLOW_TYPES = setOf("debit", "dr", "d", "purchase", "withdrawal", "outflow")
private val CSV_INFLOW_TYPES = setOf("cr", "c")
