package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.counting.STARTING_BALANCES_CATEGORY
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.migration.StagedTransaction

/** The transaction to write for [row] in [account]; [other] is the account it's being linked to, if any. */
internal fun MigrationRowCommit.transactionMap(
    edits: ActualBudgetEdits,
    row: StagedTransaction,
    account: AccountRef,
    other: AccountRef?,
): MutableMap<String, Any?> {
    val notes =
        if (markUnreviewed) {
            listOfNotNull(row.notes?.takeIf { it.isNotBlank() }, "#unreviewed").joinToString(" ")
        } else {
            row.notes
        }
    val map =
        linkedMapOf<String, Any?>(
            "id" to row.transactionId,
            "date" to row.dateIso,
            "amount" to row.amountMinor,
            "payee_name" to row.payeeName,
            "imported_payee" to row.importedPayee,
            "notes" to notes,
            "imported_id" to row.importedId,
            "cleared" to row.cleared,
        )
    val uncategorized = account.offBudget || other?.offBudget == false
    if (!uncategorized) categorize(edits, row, map)
    return map
}

/**
 * An opening balance the source left uncategorized stays so, as in Actual; Firefly III has no category for any, so its
 * go to Starting Balances like an account opened here.
 */
private fun MigrationRowCommit.categorize(
    edits: ActualBudgetEdits,
    row: StagedTransaction,
    map: MutableMap<String, Any?>,
) {
    val starting = row.openingBalance && (row.income || (row.source == MigrationSource.FIREFLY && row.categoryName == null))
    if (starting) {
        map["category"] = category(edits, STARTING_BALANCES_CATEGORY, income = true)
        map["starting_balance_flag"] = true
    } else {
        map["category"] = row.categoryName?.let { category(edits, it, row.income) }
    }
}

/** A rule may not put a category on an off-budget row, nor a transfer payee on a row that isn't linked. */
internal fun tidyRuled(
    db: ActualDatabase,
    tx: ActualTransactions,
    ids: List<String>,
    rows: Map<String, StagedTransaction>,
) {
    val marks = ids.joinToString { "?" }
    val offBudget = db.query("SELECT id FROM accounts WHERE offbudget = 1").map { it["id"] }.toSet()
    db
        .query(
            "SELECT t.id, t.parent_id, t.account, t.category, t.transfer_id, p.transfer_acct FROM v_transactions t " +
                "LEFT JOIN payees p ON p.id = t.payee WHERE t.id IN ($marks) OR t.parent_id IN ($marks)",
            *(ids + ids).toTypedArray(),
        ).forEach { saved ->
            val fields = mutableMapOf<String, Any?>()
            if (saved["account"] in offBudget && saved["category"] != null) fields["category"] = null
            if (saved["transfer_acct"] != null && saved["transfer_id"] == null) {
                val row = rows[(saved["parent_id"] ?: saved["id"]) as String]
                fields["payee"] = row?.payeeName?.let { plainPayee(db, tx, it.trim()) }
            }
            if (fields.isNotEmpty()) tx.update(saved["id"] as String, fields)
        }
}

private fun plainPayee(
    db: ActualDatabase,
    tx: ActualTransactions,
    name: String,
): String =
    db
        .first(
            "SELECT id FROM payees WHERE LOWER(name) = ? AND transfer_acct IS NULL AND tombstone = 0",
            name.lowercase(),
        )?.get("id") as String?
        ?: tx.insertPayee(name)
