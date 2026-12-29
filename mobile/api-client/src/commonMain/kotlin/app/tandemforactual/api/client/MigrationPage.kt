package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE
import app.tandemforactual.data.migration.StagedTransaction
import app.tandemforactual.data.migration.stagedRow

/** One page of staged rows, planned and written inside one edit, so nothing of it is ever left half done. */
internal class MigrationPage(
    private val commit: MigrationRowCommit,
    private val edits: ActualBudgetEdits,
    page: List<StagedTransaction>,
) {
    var skipped = 0
        private set

    private val db = commit.target.db
    private val tx = ActualTransactions(commit.target.writer)
    private val sides = MigrationExistingSides(db)
    private val mates = page.mapNotNull { it.mateSeq }.associateWith { commit.staging.stagedRow(it) }
    private val existing = existingTransactions(db, (page + mates.values).groupBy { commit.account(it.accountName).id })
    private val inserts = LinkedHashMap<Pair<String, Boolean>, MutableList<Map<String, Any?>>>()
    private val ruled = mutableMapOf<String, StagedTransaction>()

    fun add(row: StagedTransaction) {
        val mate = row.mateSeq?.let(mates::getValue)
        if (mate == null) {
            addSingle(row)
        } else if (mate.seq > row.seq) {
            addPair(row, mate)
        }
    }

    /** Returns how many transactions were added. */
    fun write(): Int {
        inserts.forEach { (key, maps) ->
            tx.addTransactions(key.first, maps, runTransfers = false, keepCategory = true, runRules = key.second)
        }
        ruled.keys.chunked(MIGRATION_BATCH_SIZE).forEach { tidyRuled(db, tx, it, ruled) }
        return inserts.values.sumOf { it.size }
    }

    private fun found(row: StagedTransaction): ExistingTransaction? = existing[commit.account(row.accountName).id to row.importedId]

    private fun addSingle(row: StagedTransaction) {
        if (found(row) != null) {
            skipped++
            return
        }
        val account = commit.account(row.accountName)
        val other = row.transferAccount?.let(commit::findAccount)?.takeIf { it.id != account.id }
        if (other == null) {
            insert(row, account)
        } else if (sides.claimCounterpart(account, other, row)) {
            skipped++
        } else {
            val earlier = sides.earlierSide(other, row)
            if (earlier == null) insert(row, account) else addBeside(row, account, other, earlier)
        }
    }

    private fun addPair(
        row: StagedTransaction,
        mate: StagedTransaction,
    ) {
        val account = commit.account(row.accountName)
        val other = commit.account(mate.accountName)
        val mine = found(row)
        val theirs = found(mate)
        when {
            mine != null && theirs != null -> {
                skipped += 2
            }

            mine != null -> {
                skipped++
                addBeside(mate, other, account, mine)
            }

            theirs != null -> {
                skipped++
                addBeside(row, account, other, theirs)
            }

            linkable(account, other) -> {
                insertLinked(row, account, other, checkNotNull(mate.transactionId))
                insertLinked(mate, other, account, checkNotNull(row.transactionId))
            }

            else -> {
                insert(row, account)
                insert(mate, other)
            }
        }
    }

    /**
     * Adds [row] when its other side is already in the budget, never removing or replacing anything there: linked to it
     * only if the user hasn't touched it, else on its own, unless it's a transfer whose other side is in this account.
     */
    private fun addBeside(
        row: StagedTransaction,
        account: AccountRef,
        other: AccountRef,
        side: ExistingTransaction,
    ) {
        if (side.transferId != null && sides.counterpartIn(account, side.transferId)) {
            skipped++
        } else if (side.transferId == null && sides.untouched(side, row) && linkable(account, other)) {
            insertLinked(row, account, other, side.id)
            tx.update(side.id, mapOf("payee" to account.transferPayee, "transfer_id" to row.transactionId))
        } else {
            insert(row, account)
        }
    }

    private fun linkable(
        account: AccountRef,
        other: AccountRef,
    ): Boolean = account.id != other.id && account.transferPayee != null && other.transferPayee != null

    private fun insert(
        row: StagedTransaction,
        account: AccountRef,
    ) {
        val rules = commit.runRules && !row.openingBalance
        val map = commit.transactionMap(edits, row, account, null)
        inserts.getOrPut(account.id to rules) { mutableListOf() } += map
        if (rules) ruled[map["id"] as String] = row
    }

    private fun insertLinked(
        row: StagedTransaction,
        account: AccountRef,
        other: AccountRef,
        partnerId: String,
    ) {
        val map = commit.transactionMap(edits, row, account, other)
        map += mapOf("payee" to other.transferPayee, "payee_name" to null, "imported_payee" to null, "transfer_id" to partnerId)
        inserts.getOrPut(account.id to false) { mutableListOf() } += map
    }
}
