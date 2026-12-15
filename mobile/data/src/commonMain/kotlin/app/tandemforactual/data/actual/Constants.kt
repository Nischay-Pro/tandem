package app.tandemforactual.data.actual

const val RULE_PREVIEW_LIMIT = 50

/** A rule preview checks only this many of the newest transactions, as Actual's does. */
const val RULE_PREVIEW_WINDOW = 5000

const val MAX_SCHEDULE_NAME_LENGTH = 100

const val MAX_REPEAT_INTERVAL = 999L

const val MAX_SCHEDULE_OCCURRENCES = 100_000L

/** A linked transaction this many days before an approximate schedule's date still pays it. */
const val EARLY_PAYMENT_DAYS = 2
