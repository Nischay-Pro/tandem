@file:Suppress("TooManyFunctions")

package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import kotlin.uuid.Uuid

/** Options controlling what a Fresh Start clone keeps from the source budget. */
data class FreshStartOptions(
    val keepCategories: Boolean = true,
    val keepPayeesRulesSchedules: Boolean = true,
    val keepClosedAccounts: Boolean = false,
    val keepCurrentMonthBudget: Boolean = false,
    val clearBankLinks: Boolean = true,
)

/** Summary of a newly uploaded Fresh Start budget; [budgetId] is its new sync group id. */
data class FreshStartResult(
    val budgetId: String,
    val name: String,
    val encrypted: Boolean,
    val openAccounts: Int,
    val startingBalancesCreated: Int,
)

/**
 * Clones [budgetId] into a brand-new server budget with today's balances and no old transactions.
 * Reads the source database in-memory via [ActualDirectBudget.snapshot], transforms a sealed scratch copy while keeping
 * `tandem_prefs` intact so [restoreBudgetAsNew] preserves any E2EE key, and never modifies the source budget.
 */
suspend fun TandemApiClient.freshStartBudget(
    budgetId: String,
    encryptionPassword: String?,
    name: String,
    options: FreshStartOptions = FreshStartOptions(),
    download: Boolean = true,
): FreshStartResult =
    call {
        val files = budgetFiles ?: throw TandemApiException("not_supported")
        val trimmed = name.trim()
        if (trimmed.isEmpty()) throw TandemApiException("invalid_budget_name")
        val snapshot = budget(budgetId, encryptionPassword, download).snapshot(files, budgetId)
        val todayIso = today()
        val (transformed, stats) =
            transformFreshStartScratch(
                files = files,
                database = snapshot,
                todayIso = todayIso,
                options = options,
                newId = newId,
            )
        val restored = restoreBudgetAsNew(transformed, null, trimmed, encryptionPassword)
        FreshStartResult(
            budgetId = restored.budgetId,
            name = restored.name,
            encrypted = restored.encrypted,
            openAccounts = stats.openAccounts,
            startingBalancesCreated = stats.startingBalancesCreated,
        )
    }

internal data class FreshStartStats(
    val openAccounts: Int,
    val startingBalancesCreated: Int,
)

internal suspend fun transformFreshStartScratch(
    files: ActualBudgetFiles,
    database: ByteArray,
    todayIso: String,
    options: FreshStartOptions,
    newId: () -> String,
): Pair<ByteArray, FreshStartStats> {
    val scratch = "fresh-start-${newId()}"
    try {
        return budgetWork({ TandemApiException("backup_unreadable", cause = it) }) {
            val db =
                if (files.canSeal) {
                    files.installSealed(scratch, database, Uuid.random().toByteArray() + Uuid.random().toByteArray(), "{}")
                } else {
                    files.install(scratch, database)
                }
            try {
                val stats = applyFreshStartTransform(db, todayIso, options, newId)
                files.snapshot(scratch) { files.exportPlain(scratch, db, it) } to stats
            } finally {
                db.close()
            }
        }
    } finally {
        files.remove(scratch)
    }
}

/**
 * Applies the Fresh Start transformation inside one SQLite transaction. Leaves `tandem_prefs` untouched so
 * [restoreBudgetAsNew] can still extract E2EE `keyInfo` before clearing sync history.
 */
internal fun applyFreshStartTransform(
    db: ActualDatabase,
    todayIso: String,
    options: FreshStartOptions,
    newId: () -> String,
): FreshStartStats {
    val todayInt = todayIso.replace("-", "").toInt()
    val currentMonthInt = todayInt / 100
    val currentMonthStr = todayIso.substring(0, 7)
    val tables = tableNames(db)
    return db.transaction {
        val openAccounts =
            db.query("SELECT id, offbudget FROM accounts WHERE tombstone = 0 AND closed = 0").map { row ->
                row["id"] as String to ((row["offbudget"] as Number).toLong() != 0L)
            }
        val balances = computeOpenBalances(db, openAccounts.map { it.first }.toSet())
        db.execute("DELETE FROM transactions")
        if ("pending_transactions" in tables) db.execute("DELETE FROM pending_transactions")
        if (!options.keepClosedAccounts) deleteClosedAccounts(db)
        if (options.clearBankLinks) clearBankSyncLinks(db, tables)
        if (!options.keepCategories) deleteNonIncomeCategories(db, tables)
        if (!options.keepPayeesRulesSchedules) clearPayeesRulesSchedules(db, tables)
        updateBudgetMonths(db, tables, options.keepCurrentMonthBudget, currentMonthInt, currentMonthStr)
        val created = insertStartingBalances(db, openAccounts, balances, todayInt, newId)
        FreshStartStats(openAccounts = openAccounts.size, startingBalancesCreated = created)
    }
}

private fun tableNames(db: ActualDatabase): Set<String> =
    db.query("SELECT name FROM sqlite_master WHERE type = 'table'").map { it["name"] as String }.toSet()

/** Computes current balances from non-parent alive rows to avoid split double-counts and orphaned children. */
private fun computeOpenBalances(
    db: ActualDatabase,
    openIds: Set<String>,
): Map<String, Long> =
    db
        .query("SELECT account, SUM(amount) AS balance FROM v_transactions_internal_alive WHERE is_parent = 0 GROUP BY account")
        .mapNotNull { row ->
            val id = row["account"] as String
            if (id !in openIds) return@mapNotNull null
            id to (row["balance"] as Number).toLong()
        }.toMap()

private fun insertStartingBalances(
    db: ActualDatabase,
    openAccounts: List<Pair<String, Boolean>>,
    balances: Map<String, Long>,
    todayInt: Int,
    newId: () -> String,
): Int {
    val nonZero = openAccounts.filter { (balances[it.first] ?: 0L) != 0L }
    if (nonZero.isEmpty()) return 0
    val (payeeId, categoryId) = ensureStartingBalancePayeeAndCategory(db, newId)
    var sortOrder = SORT_ORDER_STEP
    nonZero.forEach { (accountId, offBudget) ->
        val amount = balances.getValue(accountId)
        val txCategory = if (offBudget) null else categoryId
        db.execute(
            "INSERT INTO transactions " +
                "(id, isParent, isChild, acct, category, amount, description, date, sort_order, cleared, " +
                "reconciled, tombstone, starting_balance_flag) " +
                "VALUES (?, 0, 0, ?, ?, ?, ?, ?, ?, 1, 0, 0, 1)",
            newId(),
            accountId,
            txCategory,
            amount,
            payeeId,
            todayInt,
            sortOrder,
        )
        sortOrder += SORT_ORDER_STEP
    }
    return nonZero.size
}

private fun ensureStartingBalancePayeeAndCategory(
    db: ActualDatabase,
    newId: () -> String,
): Pair<String, String?> {
    val categoryId =
        db
            .first("SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = 'starting balances' AND tombstone = 0")
            ?.get("id") as? String
            ?: db.first("SELECT id FROM categories WHERE is_income = 1 AND tombstone = 0")?.get("id") as? String
    if (categoryId != null) ensureMapping(db, "category_mapping", "transferId", categoryId)
    val existingPayee =
        db.first("SELECT id FROM payees WHERE LOWER(name) = 'starting balance' AND tombstone = 0")?.get("id") as? String
    val payeeId =
        existingPayee ?: newId().also { id ->
            db.execute("INSERT INTO payees (id, name, tombstone) VALUES (?, 'Starting Balance', 0)", id)
        }
    ensureMapping(db, "payee_mapping", "targetId", payeeId)
    return payeeId to categoryId
}

private fun ensureMapping(
    db: ActualDatabase,
    table: String,
    targetColumn: String,
    id: String,
) {
    val existing = db.first("SELECT $targetColumn AS target FROM $table WHERE id = ?", id)
    if (existing == null) {
        db.execute("INSERT INTO $table (id, $targetColumn) VALUES (?, ?)", id, id)
    } else if (existing["target"] != id) {
        db.execute("UPDATE $table SET $targetColumn = ? WHERE id = ?", id, id)
    }
}

private fun deleteClosedAccounts(db: ActualDatabase) {
    val closedSubquery = "SELECT id FROM accounts WHERE closed = 1 OR tombstone = 1"
    val transferPayeesSubquery = "SELECT id FROM payees WHERE transfer_acct IN ($closedSubquery)"
    db.execute("DELETE FROM payee_mapping WHERE id IN ($transferPayeesSubquery) OR targetId IN ($transferPayeesSubquery)")
    db.execute("DELETE FROM payees WHERE transfer_acct IN ($closedSubquery)")
    db.execute("DELETE FROM accounts WHERE closed = 1 OR tombstone = 1")
}

private fun clearBankSyncLinks(
    db: ActualDatabase,
    tables: Set<String>,
) {
    db.execute(
        "UPDATE accounts SET account_id = NULL, bank = NULL, balance_current = NULL, balance_available = NULL, " +
            "balance_limit = NULL, account_sync_source = NULL, bank_sync_status = NULL, last_sync = NULL, last_reconciled = NULL",
    )
    if ("banks" in tables) db.execute("DELETE FROM banks")
}

private fun deleteNonIncomeCategories(
    db: ActualDatabase,
    tables: Set<String>,
) {
    val nonIncomeSubquery = "SELECT id FROM categories WHERE is_income = 0"
    db.execute("UPDATE payees SET category = NULL WHERE category IN ($nonIncomeSubquery)")
    db.execute("DELETE FROM category_mapping WHERE id IN ($nonIncomeSubquery) OR transferId IN ($nonIncomeSubquery)")
    if ("zero_budgets" in tables) db.execute("DELETE FROM zero_budgets WHERE category IN ($nonIncomeSubquery)")
    if ("reflect_budgets" in tables) db.execute("DELETE FROM reflect_budgets WHERE category IN ($nonIncomeSubquery)")
    db.execute("DELETE FROM categories WHERE is_income = 0")
    db.execute(
        "DELETE FROM category_groups WHERE is_income = 0 AND id NOT IN (SELECT cat_group FROM categories WHERE cat_group IS NOT NULL)",
    )
}

private fun clearPayeesRulesSchedules(
    db: ActualDatabase,
    tables: Set<String>,
) {
    if ("schedules_next_date" in tables) db.execute("DELETE FROM schedules_next_date")
    if ("schedules_json_paths" in tables) db.execute("DELETE FROM schedules_json_paths")
    if ("schedules" in tables) db.execute("DELETE FROM schedules")
    if ("rules" in tables) db.execute("DELETE FROM rules")
    val removableSubquery = "SELECT id FROM payees WHERE transfer_acct IS NULL AND LOWER(IFNULL(name, '')) != 'starting balance'"
    db.execute("DELETE FROM payee_mapping WHERE id IN ($removableSubquery) OR targetId IN ($removableSubquery)")
    if ("payee_locations" in tables) db.execute("DELETE FROM payee_locations WHERE payee_id IN ($removableSubquery)")
    db.execute("DELETE FROM payees WHERE transfer_acct IS NULL AND LOWER(IFNULL(name, '')) != 'starting balance'")
}

private fun updateBudgetMonths(
    db: ActualDatabase,
    tables: Set<String>,
    keepCurrentMonth: Boolean,
    currentMonthInt: Int,
    currentMonthStr: String,
) {
    if (keepCurrentMonth) {
        if ("zero_budgets" in tables) {
            db.execute("DELETE FROM zero_budgets WHERE month != ?", currentMonthInt)
            db.execute("UPDATE zero_budgets SET carryover = 0")
        }
        if ("reflect_budgets" in tables) {
            db.execute("DELETE FROM reflect_budgets WHERE month != ?", currentMonthInt)
            db.execute("UPDATE reflect_budgets SET carryover = 0")
        }
        if ("zero_budget_months" in tables) {
            db.execute("DELETE FROM zero_budget_months WHERE id != ?", currentMonthStr)
        }
        if ("created_budgets" in tables) {
            db.execute("DELETE FROM created_budgets WHERE month != ?", currentMonthStr)
        }
    } else {
        listOf("zero_budgets", "reflect_budgets", "zero_budget_months", "created_budgets")
            .filter(tables::contains)
            .forEach { db.execute("DELETE FROM $it") }
    }
}

private const val SORT_ORDER_STEP = 1024L
