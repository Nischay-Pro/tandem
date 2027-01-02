package app.tandemforactual.ui.core.importing

import app.tandemforactual.api.client.StatementImportItem
import app.tandemforactual.data.actual.TANDEM_FILE_ID_PREFIX
import app.tandemforactual.ui.core.HEX_RADIX
import app.tandemforactual.ui.core.MAX_CURRENCY_FRACTION_DIGITS
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_CHARS
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_ROWS
import app.tandemforactual.ui.core.MIN_TRANSACTION_DATE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_all_too_early
import app.tandemforactual.ui.generated.resources.accounts_import_currency_unsupported
import app.tandemforactual.ui.generated.resources.accounts_import_empty
import app.tandemforactual.ui.generated.resources.accounts_import_no_usable_rows
import app.tandemforactual.ui.generated.resources.accounts_import_row_issue
import app.tandemforactual.ui.generated.resources.accounts_import_row_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import app.tandemforactual.ui.generated.resources.accounts_import_too_many_rows
import app.tandemforactual.ui.generated.resources.transactions_date_before_minimum
import org.jetbrains.compose.resources.StringResource

internal data class StatementImportDraft(
    val date: String,
    val amountMinor: Long,
    val payeeName: String,
    val notes: String?,
    /** The hash earlier versions saved in Actual, kept only to recognise the rows they imported. */
    val hashId: String,
    val bankId: String? = null,
    val rowNumber: Int = 0,
    /**
     * What Actual saves as this row's `imported_id`: the FITID of an OFX or QFX row,
     * the `AcctSvcrRef` of a whole CAMT row, and nothing for other files.
     */
    val savedId: String? = null,
    /** The amount as the file wrote it, which reversing the statement's signs keeps. */
    val fileAmountMinor: Long = amountMinor,
)

internal data class StatementParseResult(
    val transactions: List<StatementImportDraft>,
    val skippedRows: Int,
    val firstSkippedReason: UiText? = null,
    /** The day and month order the file's dates were read with. */
    val dateOrder: StatementDateOrder? = null,
)

internal fun StatementParseResult.toStatementImportItems(): List<StatementImportItem> = transactions.map { it.toImportItem(matchId = null) }

/** What an import sends for this row, paired with the transaction [matchId] names if any. */
internal fun StatementImportDraft.toImportItem(matchId: String?): StatementImportItem =
    StatementImportItem(date, amountMinor, payeeName, notes, savedId, matchId, fileAmountMinor)

/** The statement with every amount's sign reversed, for exports that show spending as positive amounts. */
internal fun StatementParseResult.withFlippedSigns(): StatementParseResult {
    val ids = StatementImportIds()
    return copy(
        transactions =
            transactions.map { row ->
                val amount = -row.amountMinor
                row.copy(amountMinor = amount, hashId = ids.next(row.date, amount, row.payeeName))
            },
    )
}

/** A statement or row that can't be read, with the message the import sheet shows. */
internal class StatementImportParseException(
    val text: UiText,
) : IllegalArgumentException() {
    constructor(resource: StringResource, vararg args: Any) : this(uiText(resource, *args))
}

internal fun statementImportRowFailure(
    rowNumber: Int,
    error: Throwable,
): UiText {
    val message =
        (error as? StatementImportParseException)?.text
            ?: uiText(Res.string.accounts_import_row_unreadable)
    return uiText(Res.string.accounts_import_row_issue, rowNumber, message)
}

internal fun parseStatementImport(
    filename: String,
    contents: String,
    dateOrder: StatementDateOrder = StatementDateOrder.MONTH_DAY_YEAR,
    currencyFractionDigits: Int = 2,
    numberFormat: String? = null,
    csvMapping: StatementCsvColumnMapping? = null,
    spreadsheet: Boolean = false,
): StatementParseResult {
    if (currencyFractionDigits !in 0..MAX_CURRENCY_FRACTION_DIGITS) {
        throw StatementImportParseException(Res.string.accounts_import_currency_unsupported)
    }
    val content = statementContent(contents)
    val parsed =
        when (detectStatementFormat(content, filename, spreadsheet)) {
            StatementFormat.QIF -> parseQif(content, dateOrder, currencyFractionDigits, numberFormat)
            StatementFormat.OFX -> parseOfx(content, currencyFractionDigits)
            StatementFormat.CAMT -> parseCamt(content)
            StatementFormat.DELIMITED -> parseCsv(content, dateOrder, currencyFractionDigits, numberFormat, csvMapping, spreadsheet)
        }
    if (parsed.transactions.isEmpty()) {
        throw StatementImportParseException(parsed.firstSkippedReason ?: uiText(Res.string.accounts_import_no_usable_rows))
    }
    return parsed.withoutPreMinimumRows()
}

private fun statementContent(contents: String): String {
    val content = contents.removePrefix("\uFEFF").trim()
    if (content.isBlank()) throw StatementImportParseException(Res.string.accounts_import_empty)
    if (content.length > MAX_STATEMENT_IMPORT_CHARS) throw StatementImportParseException(Res.string.accounts_import_too_large)
    return content
}

private fun StatementParseResult.withoutPreMinimumRows(): StatementParseResult {
    var rejectedPreMinimumRows = 0
    var firstPreMinimumReason: UiText? = null
    val transactionsOnOrAfterMinimum =
        transactions.filter { transaction ->
            if (transaction.date < MIN_TRANSACTION_DATE) {
                rejectedPreMinimumRows++
                if (firstPreMinimumReason == null) {
                    firstPreMinimumReason =
                        uiText(Res.string.transactions_date_before_minimum, displayTransactionDate(MIN_TRANSACTION_DATE))
                }
                false
            } else {
                true
            }
        }
    if (transactionsOnOrAfterMinimum.isEmpty()) {
        throw StatementImportParseException(firstPreMinimumReason ?: uiText(Res.string.accounts_import_all_too_early))
    }
    if (transactions.size > MAX_STATEMENT_IMPORT_ROWS) {
        throw StatementImportParseException(
            pluralUiText(Res.plurals.accounts_import_too_many_rows, MAX_STATEMENT_IMPORT_ROWS, MAX_STATEMENT_IMPORT_ROWS),
        )
    }
    return copy(
        transactions = transactionsOnOrAfterMinimum,
        skippedRows = skippedRows + rejectedPreMinimumRows,
        firstSkippedReason = firstSkippedReason ?: firstPreMinimumReason,
    )
}

private const val FNV_OFFSET_BASIS = 0xcbf29ce484222325UL
private const val FNV_PRIME = 0x100000001b3UL
private const val IMPORT_HASH_HEX_DIGITS = 16

/** Hashes derived from each row, so the same statement gives the same ones however often it's read. */
internal class StatementImportIds {
    private val occurrences = mutableMapOf<String, Int>()
    private val used = mutableSetOf<String>()

    fun next(
        date: String,
        amount: Long,
        payee: String,
    ): String {
        var generated = stableImportId(date, amount, payee, occurrences)
        while (!used.add(generated)) generated = stableImportId(date, amount, payee, occurrences)
        return generated
    }
}

private fun stableImportId(
    date: String,
    amount: Long,
    payee: String,
    occurrences: MutableMap<String, Int>,
): String {
    val normalizedPayee = payee.trim().lowercase().replace(Regex("\\s+"), " ")
    val identity = "$date|$amount|${normalizedPayee.length}:$normalizedPayee"
    val occurrence = (occurrences[identity] ?: 0) + 1
    occurrences[identity] = occurrence
    var hash = FNV_OFFSET_BASIS
    identity.forEach { character ->
        hash = (hash xor character.code.toULong()) * FNV_PRIME
    }
    return "$TANDEM_FILE_ID_PREFIX${hash.toString(HEX_RADIX).padStart(IMPORT_HASH_HEX_DIGITS, '0')}-$occurrence"
}
