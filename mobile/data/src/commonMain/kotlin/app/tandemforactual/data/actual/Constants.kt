package app.tandemforactual.data.actual

/** The last date that still sorts as text, after every transaction's date. */
internal const val LAST_TEXT_DATE = "9999-12-31"

const val RULE_PREVIEW_LIMIT = 50

/** A rule preview checks only this many of the newest transactions, as Actual's does. */
const val RULE_PREVIEW_WINDOW = 5000

const val MAX_SCHEDULE_NAME_LENGTH = 100

const val MAX_REPEAT_INTERVAL = 999L

const val MAX_SCHEDULE_OCCURRENCES = 100_000L

/** A linked transaction this many days before an approximate schedule's date still pays it. */
const val EARLY_PAYMENT_DAYS = 2

/** Actual's condition field for the group a transaction's account is in. */
internal const val ACCOUNT_GROUP_FIELD = "account_group"

internal const val HAS_NONE_OF_TAGS = "hasNoneOfTags"

/** The record type of an account group on the device. */
internal const val ACCOUNT_GROUP_RECORD = "account-group"

// What a transaction carries only when read for the rule editor's list, which Actual builds as a filter, not by running the rule.
internal const val EDITOR_LIST_FIELD = "_editor_list"
internal const val SPLIT_NOTE_FIELD = "_split_note"

/** Where a transaction body keeps Actual's `sort_order`, which orders transactions within a day, newest first. */
internal const val TRANSACTION_SORT_ORDER_FIELD = "sortOrder"

/** Where a schedule post or unpost carries the id of the transaction the post adds, so Undo removes only that one. */
const val SCHEDULE_POST_TRANSACTION_ID_FIELD = "transactionId"

/** The date a schedule post or its unpost gives the transaction, when it isn't the schedule's next date. */
const val SCHEDULE_POST_DATE_FIELD = "postDate"
