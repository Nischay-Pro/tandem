package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.BudgetRecordEntity

/** Account and applicable transaction fields after filtering and validation. */
internal data class ValidatedNewTransactionTarget(
    val account: BudgetRecordEntity,
    val categoryId: String?,
    val splitLines: List<Pair<Long, String>>?,
)
