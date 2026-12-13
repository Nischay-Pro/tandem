package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity

internal fun record(
    type: String,
    id: String,
    name: String? = null,
    json: String? = null,
) = BudgetRecordEntity(
    budgetId = "budget",
    recordType = type,
    recordId = id,
    remoteJson = json,
    remoteRevision = "revision",
    localJson = null,
    localDeleted = false,
    remoteDeleted = false,
    syncGeneration = "generation",
    recordDate = null,
    accountId = null,
    categoryId = null,
    payeeId = null,
    amountMinor = null,
    budgetMonth = null,
    displayName = name,
)
