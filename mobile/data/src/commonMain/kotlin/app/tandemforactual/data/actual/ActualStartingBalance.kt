package app.tandemforactual.data.actual

/** The cleared Starting Balance transaction Actual adds, dated today, to a new account that starts with a balance. */
internal fun ActualBudgetEdits.addStartingBalance(
    accountId: String,
    offBudget: Boolean,
    balance: Long,
) {
    val (payee, category) = startingBalancePayee(writer)
    transactions.insert(
        linkedMapOf(
            "account" to accountId,
            "amount" to balance,
            "category" to if (offBudget) null else category,
            "payee" to payee,
            "date" to today(),
            "cleared" to true,
            "starting_balance_flag" to true,
        ),
    )
}

/** `getStartingBalancePayee`: the Starting Balance payee, made when missing, and the income category its transaction takes. */
internal fun startingBalancePayee(writer: ActualWriter): Pair<String, String?> {
    val db = writer.db
    val category =
        db
            .first(
                "SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = 'starting balances' AND tombstone = 0",
            )?.get("id") as String?
            ?: db.first("SELECT id FROM categories WHERE is_income = 1 AND tombstone = 0")?.get("id") as String?
    val payee =
        db.first("SELECT id FROM payees WHERE LOWER(name) = 'starting balance' AND tombstone = 0")?.get("id") as String?
            ?: ActualTransactions(writer).insertPayee("Starting Balance")
    return payee to category
}
