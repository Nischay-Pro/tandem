package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.migration.StagedTransaction
import app.tandemforactual.data.migration.YNAB_TRANSFER_PREFIX

/** Finds what the budget already holds of a transfer row's money, without changing any of it. */
internal class MigrationExistingSides(
    private val db: ActualDatabase,
) {
    /** Whether [side] is still the unlinked other side of [row] as it was imported. */
    fun untouched(
        side: ExistingTransaction,
        row: StagedTransaction,
    ): Boolean = !side.edited && side.amount == -row.amountMinor && side.date == dateNumber(row)

    /** Whether transaction [id] is in [account]; if so it now stands for one row of this import. */
    fun counterpartIn(
        account: AccountRef,
        id: String,
    ): Boolean {
        val there = db.first("SELECT id FROM v_transactions WHERE id = ? AND account = ?", id, account.id) != null
        if (there) claim(id)
        return there
    }

    /**
     * Whether [account] already holds [row]'s money: the other side Actual made when the user turned a row imported
     * into [other] into a transfer here. Each one stands for one row only.
     */
    fun claimCounterpart(
        account: AccountRef,
        other: AccountRef,
        row: StagedTransaction,
    ): Boolean {
        val made =
            db.first(
                "SELECT c.id FROM v_transactions c JOIN v_transactions s ON s.id = c.transfer_id " +
                    "WHERE c.account = ? AND c.date = ? AND c.amount = ? AND c.imported_id IS NULL AND s.account = ? " +
                    "AND s.imported_id IS NOT NULL AND c.id NOT IN (SELECT id FROM migration_staging_claimed) LIMIT 1",
                account.id,
                dateNumber(row),
                row.amountMinor,
                other.id,
            )
        made?.let { claim(it["id"] as String) }
        return made != null
    }

    /** The unlinked other side of [row] that an earlier YNAB import left in [other], known by its transfer payee. */
    fun earlierSide(
        other: AccountRef,
        row: StagedTransaction,
    ): ExistingTransaction? =
        db
            .query(
                EXISTING_TRANSACTION +
                    "WHERE t.account = ? AND t.date = ? AND t.amount = ? AND t.transfer_id IS NULL AND LOWER(t.imported_payee) = ?",
                other.id,
                dateNumber(row),
                -row.amountMinor,
                (YNAB_TRANSFER_PREFIX + row.accountName).lowercase(),
            ).map(::existingTransaction)
            .firstOrNull { !it.edited }

    private fun claim(id: String) = db.execute("INSERT OR IGNORE INTO migration_staging_claimed (id) VALUES (?)", id)

    private fun dateNumber(row: StagedTransaction): Long = row.dateIso.replace("-", "").toLong()
}
