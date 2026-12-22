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
    private val days = rows.mapNotNull { isoDayNumber(it.date) }.let { (it.minOrNull() ?: 0)..(it.maxOrNull() ?: -1) }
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
     * Whether [transaction] may be a different purchase than [row], so the person decides. It has the bank's id with
     * another amount; or the same amount with another id, which bank sync also gives the same purchase; or another import
     * brought it in and its own row may be missing from this file.
     */
    fun mayBeAnother(
        row: StatementImportDraft,
        transaction: StatementLedgerTransaction,
    ): Boolean {
        val sameDate = transaction.fileDate == null && transaction.date == row.date && isCovered(row.date, margin = 0)
        return hasOnlyIdAndDate(row, transaction) || (hasOtherId(row, transaction) && !transaction.bankSynced) ||
            (wasImported(transaction) && !sameDate && !hasOwnRow(transaction))
    }

    /**
     * The row this device read the transaction from. For one it has no such note of, the same date, amount and imported
     * payee, or a date a few days off as long as its own row must be in this file, and so claims it first.
     */
    private fun sameImport(
        row: StatementImportDraft,
        transaction: StatementLedgerTransaction,
    ): Boolean =
        when {
            hasOtherId(row, transaction) -> {
                false
            }

            transaction.fileDate != null -> {
                transaction.fileDate == row.date && transaction.fileAmountMinor == row.fileAmountMinor &&
                    payeeKey(transaction.filePayee) == payeeKey(row.payeeName)
            }

            row.amountMinor != transaction.amountMinor -> {
                false
            }

            else -> {
                val sameDay = row.date == transaction.date || (isNear(row, transaction) && hasOwnRow(transaction))
                sameDay && wasRead(transaction) && payeeKey(row.payeeName) == payeeKey(transaction.importedPayee)
            }
        }

    /**
     * Whether the row [transaction] came from is certain to be in this file. A matched transaction keeps the date the person
     * typed, up to a week from the bank's, so without the bank's date it has to be a week inside both ends.
     */
    private fun hasOwnRow(transaction: StatementLedgerTransaction): Boolean {
        val margin = if (transaction.fileDate == null) MATCH_WINDOW_DAYS else 0
        return isCovered(transaction.fileDate ?: transaction.date, margin)
    }

    /** Whether the file has every row of [date] and [margin] days around it; its first and last days may be cut short. */
    private fun isCovered(
        date: String,
        margin: Int,
    ): Boolean {
        val day = isoDayNumber(date)
        return day != null && day - margin > days.first && day + margin < days.last
    }
}

private class RowPair(
    val index: Int,
    val transaction: StatementLedgerTransaction,
    val days: Int,
)

private fun wasImported(transaction: StatementLedgerTransaction): Boolean =
    transaction.fileDate != null || transaction.importedId?.let { !isTandemId(it) } ?: wasRead(transaction)

/** A transaction entered by hand can have an imported payee too, when its payee was new, but it starts out uncleared. */
private fun wasRead(transaction: StatementLedgerTransaction): Boolean = transaction.importedPayee != null && transaction.cleared

private fun hasOtherId(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean = row.savedId != null && bankImportedId(transaction.importedId).let { it != null && it != row.savedId }

private fun sameHash(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean = transaction.importedId == row.hashId

/**
 * The bank's id with the same amount nearby, since some banks reuse ids. Correcting an amount keeps what the file said, and
 * reversing wrong signs keeps the date.
 */
private fun sameBankId(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean {
    val reversed = transaction.amountMinor == -row.amountMinor && transaction.date == row.date
    val sameAmount = row.amountMinor == transaction.amountMinor || row.fileAmountMinor == transaction.fileAmountMinor
    return row.bankId != null && transaction.importedId == row.bankId && ((sameAmount && isNear(row, transaction)) || reversed)
}

/**
 * The bank's id and date with another amount: either a correction made since, which only the device that read the file can
 * tell, or an id the bank reused.
 */
internal fun hasOnlyIdAndDate(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean =
    row.savedId != null && transaction.importedId == row.savedId && transaction.fileDate == null &&
        transaction.date == row.date && transaction.amountMinor != row.amountMinor

private fun isNear(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Boolean = daysApart(row, transaction) <= MATCH_WINDOW_DAYS

private fun daysApart(
    row: StatementImportDraft,
    transaction: StatementLedgerTransaction,
): Int {
    val from = isoDayNumber(row.date)
    val to = isoDayNumber(transaction.fileDate ?: transaction.date)
    return if (from == null || to == null) Int.MAX_VALUE else kotlin.math.abs(to - from)
}

/** Tandem title-cases a payee it saves and Actual may not, so only letters and other marks count, not case or spacing. */
private fun payeeKey(payee: String?): String = payee.orEmpty().lowercase().filterNot(Char::isWhitespace)
