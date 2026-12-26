package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase

internal fun deleteClosedAccounts(db: ActualDatabase) {
    val closedSubquery = "SELECT id FROM accounts WHERE closed = 1 OR tombstone = 1"
    val transferPayeesSubquery = "SELECT id FROM payees WHERE transfer_acct IN ($closedSubquery)"
    db.execute("DELETE FROM payee_mapping WHERE id IN ($transferPayeesSubquery) OR targetId IN ($transferPayeesSubquery)")
    db.execute("DELETE FROM payees WHERE transfer_acct IN ($closedSubquery)")
    db.execute("DELETE FROM accounts WHERE closed = 1 OR tombstone = 1")
}

internal fun clearBankSyncLinks(
    db: ActualDatabase,
    tables: Set<String>,
) {
    db.execute(
        "UPDATE accounts SET account_id = NULL, bank = NULL, balance_current = NULL, balance_available = NULL, " +
            "balance_limit = NULL, account_sync_source = NULL, bank_sync_status = NULL, last_sync = NULL, last_reconciled = NULL",
    )
    if ("banks" in tables) db.execute("DELETE FROM banks")
}

internal fun deleteNonIncomeCategories(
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

internal fun clearPayeesRulesSchedules(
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

internal fun updateBudgetMonths(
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
