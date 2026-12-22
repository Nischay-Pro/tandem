package app.tandemforactual.data.actual

/** A budget edit the gateway would have refused; [message] is shown to the user. */
class ActualEditException(
    message: String,
    val code: String? = null,
) : IllegalArgumentException(message)

internal const val SORT_INCREMENT = 16384.0
internal const val MAX_BUDGET_AMOUNT_MINOR = 100_000_000_000L

/**
 * Account, payee, category, budget and rule edits with the gateway's checks and Actual's handlers
 * (`accounts/app.ts`, `budget/app.ts`, `budget/actions.ts`, `db/index.ts`, `rules/app.ts`).
 */
class ActualBudgetEdits(
    internal val writer: ActualWriter,
    internal val today: () -> String,
    internal val transactions: ActualTransactions = ActualTransactions(writer),
    internal val release: () -> ActualRelease = { ActualRelease.entries.last() },
) {
    internal val db get() = writer.db

    fun linkBankAccount(
        accountId: String,
        source: String,
        providerAccountId: String,
        bankId: String,
        bankName: String?,
    ) = ActualBankSync(writer, today = today).linkAccount(accountId, source, providerAccountId, bankId, bankName)

    fun unlinkBankAccount(accountId: String) = ActualBankSync(writer, today = today).unlinkAccount(accountId)

    fun setBankSyncInterval(minutes: Int) = ActualBankSync(writer, today = today).setSyncIntervalMinutes(minutes)

    fun setReviewNewBankTransactions(on: Boolean) = ActualBankSync(writer, today = today).setReviewsNewTransactions(on)

    /** `transactions-import`: reconciles statement rows into an account the way Actual does. */
    fun importTransactions(
        accountId: String,
        rows: List<ImportRow>,
        reviewed: Boolean = false,
    ): ImportResult =
        ActualImport(writer)
            .reconcile(accountId, rows, reviewed = reviewed)
            .also { TandemFileImports(db).add(it.added + it.updated) }

    val schedules = ActualScheduleEdits(writer, today)

    internal fun fail(message: String): Nothing = throw ActualEditException(message)

    internal fun accounts() = db.query("SELECT * FROM accounts WHERE tombstone = 0 ORDER BY sort_order, name")

    internal fun categories() = db.query("SELECT * FROM categories WHERE tombstone = 0 ORDER BY sort_order, id")

    internal fun groups() = db.query("SELECT * FROM category_groups WHERE tombstone = 0 ORDER BY is_income, sort_order, id")

    internal fun payees() =
        db.query(
            "SELECT p.*, COALESCE(a.name, p.name) AS name FROM payees p " +
                "LEFT JOIN accounts a ON (p.transfer_acct = a.id AND a.tombstone = 0) " +
                "WHERE p.tombstone = 0 AND (p.transfer_acct IS NULL OR a.id IS NOT NULL)",
        )

    internal fun tracking() = db.isTracking()
}

internal fun ActualDatabase.isTracking() = first("SELECT value FROM preferences WHERE id = 'budgetType'")?.get("value") == "tracking"

internal fun ActualBudgetEdits.budgetTable() = db.budgetTable()

internal fun ActualDatabase.budgetTable() = if (isTracking()) "reflect_budgets" else "zero_budgets"

/** Actual's synced `budgetType`; each type keeps its own amounts, so switching back finds them as they were. */
fun ActualBudgetEdits.setBudgetType(type: String) =
    writer.batch {
        if (type != "envelope" && type != "tracking") fail("Choose an envelope or tracking budget")
        writer.update("preferences", "budgetType", mapOf("value" to type))
    }
