package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.state.NewSplitPart

/** Account and applicable transaction fields after filtering and validation. */
internal data class ValidatedNewTransactionTarget(
    val account: BudgetRecordEntity,
    val categoryId: String?,
    val splitLines: List<NewSplitPart>?,
)
