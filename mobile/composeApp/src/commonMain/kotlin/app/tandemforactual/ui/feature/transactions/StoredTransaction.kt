package app.tandemforactual.ui.feature.transactions

/** What this budget holds of the shown transaction: nothing before it is read, a row, a row Actual deleted, or no row at all. */
internal enum class StoredTransaction { LOADING, PRESENT, DELETED_IN_ACTUAL, MISSING }
