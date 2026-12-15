package app.tandemforactual.data.actual

const val RULE_PREVIEW_LIMIT = 50

const val MAX_SCHEDULE_NAME_LENGTH = 100

const val MAX_REPEAT_INTERVAL = 999L

const val MAX_SCHEDULE_OCCURRENCES = 100_000L

/** Where a transaction body keeps Actual's `sort_order`, which orders transactions within a day, newest first. */
internal const val TRANSACTION_SORT_ORDER_FIELD = "sortOrder"

/** Where a schedule post or unpost carries the id of the transaction the post adds, so Undo removes only that one. */
const val SCHEDULE_POST_TRANSACTION_ID_FIELD = "transactionId"
