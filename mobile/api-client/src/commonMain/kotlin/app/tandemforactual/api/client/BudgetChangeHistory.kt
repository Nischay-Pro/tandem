package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ChangeSet

/** The budget's recent edits, and which device id is this one so the list can say "This device". */
data class BudgetChangeHistory(
    val deviceNode: String,
    val changes: List<ChangeSet>,
)
