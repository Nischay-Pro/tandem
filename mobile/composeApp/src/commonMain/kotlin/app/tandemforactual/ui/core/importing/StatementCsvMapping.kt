package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_CHARS
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_empty
import app.tandemforactual.ui.generated.resources.accounts_import_too_large

internal enum class StatementDateOrder {
    MONTH_DAY_YEAR,
    DAY_MONTH_YEAR,
}

internal data class StatementCsvColumn(
    val index: Int,
    val name: String,
)

internal data class StatementCsvColumnMapping(
    val dateColumn: Int? = null,
    val amountColumn: Int? = null,
    val debitColumn: Int? = null,
    val creditColumn: Int? = null,
    val referenceColumn: Int? = null,
    val payeeColumn: Int? = null,
    val notesColumn: Int? = null,
) {
    val isUsable: Boolean
        get() = dateColumn != null && (amountColumn != null || debitColumn != null || creditColumn != null)

    fun isValidFor(columnCount: Int): Boolean =
        isUsable &&
            listOf(dateColumn, amountColumn, debitColumn, creditColumn, referenceColumn, payeeColumn, notesColumn)
                .filterNotNull()
                .all { it in 0 until columnCount }
}

internal data class StatementCsvLayout(
    val columns: List<StatementCsvColumn>,
    val suggestedMapping: StatementCsvColumnMapping,
)

internal fun inspectStatementCsv(
    contents: String,
    spreadsheet: Boolean = false,
): StatementCsvLayout {
    val content = contents.removePrefix("\uFEFF").trim()
    if (content.isBlank()) throw StatementImportParseException(Res.string.accounts_import_empty)
    if (content.length > MAX_STATEMENT_IMPORT_CHARS) throw StatementImportParseException(Res.string.accounts_import_too_large)
    val structure = readStatementCsvStructure(content, spreadsheet)
    return StatementCsvLayout(
        columns = structure.header.mapIndexed { index, name -> StatementCsvColumn(index, name.ifBlank { "Column ${index + 1}" }) },
        suggestedMapping = suggestedCsvMapping(structure),
    )
}

internal val CSV_REFERENCE_COLUMNS =
    setOf(
        "fitid",
        "transactionid",
        "transactionreference",
        "transactionref",
        "reference",
        "referenceid",
        "referencenumber",
        "bankreference",
        "traceid",
        "id",
    )

/** Columns named the way banks name them, with the date, amount and payee found from the rows when a name doesn't say. */
internal fun suggestedCsvMapping(structure: StatementCsvStructure): StatementCsvColumnMapping {
    val normalized = if (structure.headerIndex == null) emptyList() else structure.header.map(::normalizeColumn)

    fun column(
        aliases: Collection<String>,
        prefix: String? = null,
    ): Int? =
        aliases.firstNotNullOfOrNull { alias -> normalized.indexOf(alias).takeIf { it >= 0 } }
            ?: prefix?.let { p -> normalized.indexOfFirst { it.startsWith(p) }.takeIf { it >= 0 } }

    val samples = structure.dataRows.take(CONTENT_SAMPLE_ROWS).map { it.value }
    val dateColumn = column(DATE_COLUMNS) ?: columnWhereMost(samples, structure.header.size) { looksLikeStatementDate(it) }
    val debitColumn = column(DEBIT_COLUMNS)
    val creditColumn = column(CREDIT_COLUMNS)
    val amountColumn =
        column(AMOUNT_COLUMNS, prefix = "amount")
            ?: if (debitColumn == null && creditColumn == null) onlyAmountColumn(samples, structure.header.size, dateColumn) else null
    val referenceColumn = column(CSV_REFERENCE_COLUMNS)
    val taken = setOfNotNull(dateColumn, amountColumn, debitColumn, creditColumn, referenceColumn)
    val notesColumn = column(NOTES_COLUMNS)
    val payeeColumn =
        column(PAYEE_COLUMNS)
            ?: column(PURPOSE_COLUMNS)
            ?: longestTextColumn(samples, taken + setOfNotNull(notesColumn) + columnsNamed(normalized, KIND_COLUMNS))
            ?: longestTextColumn(samples, taken + setOfNotNull(notesColumn))
    return StatementCsvColumnMapping(
        dateColumn = dateColumn,
        amountColumn = amountColumn,
        debitColumn = debitColumn,
        creditColumn = creditColumn,
        referenceColumn = referenceColumn,
        payeeColumn = payeeColumn,
        notesColumn = notesColumn.takeIf { it != payeeColumn },
    )
}

private const val CONTENT_SAMPLE_ROWS = 50

private val DATE_COLUMNS =
    listOf(
        "date",
        "transactiondate",
        "posteddate",
        "postingdate",
        "postedon",
        "transactiondateposted",
        "bookingdate",
        "valuedate",
        "datum",
        "buchungsdatum",
        "buchungstag",
        "fecha",
    )
private val AMOUNT_COLUMNS = listOf("amount", "transactionamount", "value", "betrag", "bedrag", "importe", "montant")
private val DEBIT_COLUMNS =
    setOf("debit", "debits", "debitamount", "withdrawal", "withdrawals", "outflow", "moneyout", "paidout")
private val CREDIT_COLUMNS =
    setOf("credit", "credits", "creditamount", "deposit", "deposits", "inflow", "moneyin", "paidin")
private val PAYEE_COLUMNS =
    listOf(
        "payee",
        "name",
        "merchant",
        "description",
        "transactiondescription",
        "counterparty",
        "narrative",
        "details",
        "transaction",
        "empfänger",
        "empfaenger",
        "zahlungsempfänger",
        "zahlungsempfaenger",
        "auftraggeber",
        "beguenstigter",
        "begünstigter",
        "zahlungspflichtiger",
        "auftraggeberempfänger",
        "auftraggeberempfaenger",
        "begünstigterzahlungspflichtiger",
        "beguenstigterzahlungspflichtiger",
        "namezahlungsbeteiligter",
        "zahlungsbeteiligter",
    )
private val PURPOSE_COLUMNS = listOf("verwendungszweck", "zweck")
private val NOTES_COLUMNS = listOf("memo", "notes", "note") + PURPOSE_COLUMNS

/** Columns that say what kind of booking a row is or its currency, so they are never a payee while another text column exists. */
private val KIND_COLUMNS =
    setOf(
        "buchungstext",
        "buchungsart",
        "umsatzart",
        "vorgang",
        "transaktionstyp",
        "type",
        "transactiontype",
        "currency",
        "waehrung",
        "währung",
    )

private fun columnsNamed(
    normalized: List<String>,
    names: Set<String>,
): Set<Int> = normalized.indices.filterTo(mutableSetOf()) { normalized[it] in names }

private fun columnWhereMost(
    rows: List<List<String>>,
    width: Int,
    test: (String) -> Boolean,
): Int? =
    (0 until width)
        .map { index -> index to rows.count { test(it.cell(index)) } }
        .filter { (_, count) -> count > 0 && count * 2 >= rows.size }
        .maxByOrNull { it.second }
        ?.first

private fun onlyAmountColumn(
    rows: List<List<String>>,
    width: Int,
    dateColumn: Int?,
): Int? =
    (0 until width)
        .filter { index -> index != dateColumn && rows.isNotEmpty() && rows.all { looksLikeStatementAmount(it.cell(index)) } }
        .singleOrNull()

private fun longestTextColumn(
    rows: List<List<String>>,
    taken: Set<Int>,
): Int? =
    (0 until (rows.maxOfOrNull { it.size } ?: 0))
        .filter { it !in taken }
        .map { index -> index to rows.sumOf { row -> row.cell(index).count(Char::isLetter) } }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first
