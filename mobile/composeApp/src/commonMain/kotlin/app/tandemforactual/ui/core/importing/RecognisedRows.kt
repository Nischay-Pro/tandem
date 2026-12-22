package app.tandemforactual.ui.core.importing

import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.data.actual.bankImportedId
import app.tandemforactual.data.actual.isTandemId
import app.tandemforactual.ui.core.MATCH_WINDOW_DAYS

/** Rows Actual already has, with the transaction each one is; every transaction counts for one row. */
internal class RecognisedRows(
    rows: List<StatementImportDraft>,
    ledger: List<StatementLedgerTransaction>,
) {
    private val dates = rows.minOfOrNull { it.date }.orEmpty()..rows.maxOfOrNull { it.date }.orEmpty()
    private val taken = mutableSetOf<String>()

    val byRow: Map<Int, StatementLedgerTransaction> =
        buildMap {
            val left = rows.withIndex().toMutableList()
            val ways = listOf(::sameHash, ::sameBankId, ::sameImport)
            for (same in ways) {
                val pairs =
                    left.flatMap { (index, row) ->
                        ledger.filter { same(row, it) }.map { RowPair(index, it, daysApart(row, it)) }
                    }
                for (pair in pairs.sortedBy { it.days }) {
                    if (pair.index !in this && taken.add(pair.transaction.id)) put(pair.index, pair.transaction)
                }
                left.removeAll { it.index in this }
            }
        }

    /**
     * Recognised rows whose transaction still lacks the bank's id, so importing them saves it. Actual never changes a
     * reconciled transaction.
     */
    val missingId: Map<Int, StatementLedgerTransaction> =
        byRow.filter { (index, transaction) ->
            rows[index].savedId != null && bankImportedId(transaction.importedId) == null && !transaction.reconciled
        }

    /**
     * Whether [transaction] came from another import, before or after this file's dates. It may be a different purchase of
     * the same amount, so it never pairs with a row on its own.
     */
    fun fromAnotherImport(transaction: StatementLedgerTransaction): Boolean = wasImported(transaction) && transaction.date !in dates

    /**
     * The same date, amount and imported payee. A transaction matched by an earlier import keeps its own date, so one a few
     * days away counts too, but only inside the file's dates, where a purchase the bank dated that day has its own row.
     */
    private fun sameImport(
        row: StatementImportDraft,
        transaction: StatementLedgerTransaction,
    ): Boolean {
        if (row.amountMinor != transaction.amountMinor) return false
        val differentId = row.savedId != null && bankImportedId(transaction.importedId) != null
        val imported = transaction.importedPayee != null && transaction.cleared && !differentId
        val near = row.date == transaction.date || (transaction.date in dates && isNear(row, transaction))
        return imported && near && payeeKey(row.payeeName) == payeeKey(transaction.importedPayee)
    }
}

private class RowPair(
    val index: Int,
    val transaction: StatementLedgerTransaction,
    val days: Int,
)

/** A transaction entered by hand can have an imported payee too, when its payee was new, but it starts out uncleared. */
private fun wasImported(transaction: StatementLedgerTransaction): Boolean =
    transaction.importedId?.let { !isTandemId(it) } ?: (transaction.importedPayee != null && transaction.cleared)

private fun sameHash(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean = transaction.importedId == row.hashId

/** The bank's id with the same amount nearby, since some banks reuse ids. Reversing wrong signs keeps the date. */
private fun sameBankId(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean {
    val reversed = transaction.amountMinor == -row.amountMinor && transaction.date == row.date
    val sameAmount = transaction.amountMinor == row.amountMinor && isNear(row, transaction)
    return row.bankId != null && transaction.importedId == row.bankId && (sameAmount || reversed)
}

private fun isNear(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean = daysApart(row, transaction) <= MATCH_WINDOW_DAYS

private fun daysApart(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Int {
    val from = isoDayNumber(row.date)
    val to = isoDayNumber(transaction.date)
    return if (from == null || to == null) Int.MAX_VALUE else kotlin.math.abs(to - from)
}

/** Tandem title-cases a payee it saves and Actual may not, so only letters and other marks count, not case or spacing. */
private fun payeeKey(payee: String?): String = payee.orEmpty().lowercase().filterNot(Char::isWhitespace)
