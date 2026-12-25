package app.tandemforactual.data.store

import app.tandemforactual.data.database.SearchableBudgetTransaction

/**
 * [this] with each account, category, payee and date held once. Reading rows makes a new string for every cell, so a
 * budget of 50,000 transactions held 200,000 equal ones. The pool lives only for this call.
 */
internal fun List<SearchableBudgetTransaction>.sharingValues(): List<SearchableBudgetTransaction> {
    val pool = HashMap<String, String>()

    fun String?.shared(): String? = this?.let { pool.getOrPut(it) { it } }
    return map { row ->
        row.copy(
            recordDate = row.recordDate.shared(),
            accountId = row.accountId.shared(),
            categoryId = row.categoryId.shared(),
            payeeId = row.payeeId.shared(),
        )
    }
}
