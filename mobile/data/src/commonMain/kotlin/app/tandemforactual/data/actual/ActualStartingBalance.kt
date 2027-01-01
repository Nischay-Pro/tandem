package app.tandemforactual.data.actual

import app.tandemforactual.data.counting.STARTING_BALANCES_CATEGORY
import app.tandemforactual.data.counting.STARTING_BALANCE_PAYEE

/** The cleared Starting Balance transaction Actual adds, dated today, to a new account that starts with a balance. */
internal fun ActualBudgetEdits.addStartingBalance(
    accountId: String,
    offBudget: Boolean,
    balance: Long,
) {
    val (payee, category) = startingBalancePayee(writer)
    transactions.insert(
        linkedMapOf(
            "id" to writer.rowIds.created(accountId, "transactions"),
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
                "SELECT id FROM categories WHERE is_income = 1 AND LOWER(name) = ? AND tombstone = 0",
                STARTING_BALANCES_CATEGORY.lowercase(),
            )?.get("id") as String?
            ?: db.first("SELECT id FROM categories WHERE is_income = 1 AND tombstone = 0")?.get("id") as String?
    val payee =
        db
            .first("SELECT id FROM payees WHERE LOWER(name) = ? AND tombstone = 0", STARTING_BALANCE_PAYEE.lowercase())
            ?.get("id") as String?
            ?: ActualTransactions(writer).insertPayee(STARTING_BALANCE_PAYEE, writer.rowIds.payee(STARTING_BALANCE_PAYEE))
    return payee to category
}
