package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.migration.MigrationStagingStore
import app.tandemforactual.data.migration.StagedTransaction

/**
 * Writes staged rows the way Actual's own importers do: income in the income group, both sides of a transfer linked
 * in one write, and no categories on off-budget accounts.
 */
internal class MigrationRowCommit(
    val target: ActualDirectBudget,
    val todayIso: String,
    val staging: MigrationStagingStore,
    val runRules: Boolean,
    val markUnreviewed: Boolean,
) {
    var accountsCreated = 0
        private set
    var categoriesCreated = 0
        private set
    var skippedDuplicates = 0
        private set

    private val accounts = mutableMapOf<String, AccountRef>()
    private val lookups = CategoryLookups()

    fun account(name: String): AccountRef = accounts.getValue(accountKey(name))

    fun findAccount(name: String): AccountRef? = accounts[accountKey(name)]

    /** Accounts come first, so a transfer's first side can already name the other one. */
    suspend fun createAccounts(
        names: List<String>,
        offBudget: Set<String>,
        closed: Set<String>,
    ) {
        loadExistingLookups(target, accounts, lookups)
        val off = offBudget.map(::accountKey).toSet()
        val shut = closed.map(::accountKey).toSet()
        val missing = names.distinctBy(::accountKey).filterNot { accountKey(it) in accounts }
        if (missing.isNotEmpty()) {
            target.edit(todayIso, once = null) { edits ->
                missing.forEach { name ->
                    val key = accountKey(name)
                    val id = edits.createAccount(name, key in off, null)
                    if (key in shut) target.writer.update("accounts", id, mapOf("closed" to 1L))
                    accounts[key] = AccountRef(id, key in off)
                }
            }
            accountsCreated = missing.size
        }
        val payees =
            target.db
                .query("SELECT id, transfer_acct FROM payees WHERE transfer_acct IS NOT NULL AND tombstone = 0")
                .associate { it["transfer_acct"] as String to it["id"] as String }
        accounts.entries.forEach { it.setValue(it.value.copy(transferPayee = payees[it.value.id])) }
    }

    /** Returns how many transactions [page] added. A linked pair is added whole, with its first side. */
    suspend fun commitPage(page: List<StagedTransaction>): Int {
        var written = 0
        target.edit(todayIso, once = null) { edits ->
            val migration = MigrationPage(this, edits, page)
            page.forEach(migration::add)
            written = migration.write()
            skippedDuplicates += migration.skipped
        }
        return written
    }

    fun category(
        edits: ActualBudgetEdits,
        name: String,
        income: Boolean,
    ): String = ensureCategory(edits, name, income, lookups) { categoriesCreated++ }
}
