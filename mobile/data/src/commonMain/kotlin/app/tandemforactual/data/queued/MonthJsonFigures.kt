package app.tandemforactual.data.queued

import kotlinx.serialization.json.JsonObject

internal fun JsonObject.assignedMinor(): Long = long(BUDGETED_FIELD) ?: long(ASSIGNED_FIELD) ?: 0L

internal fun JsonObject.activityMinor(): Long = long(ACTIVITY_FIELD) ?: long(SPENT_FIELD) ?: long(RECEIVED_FIELD) ?: 0L

internal fun JsonObject.balanceMinor(): Long = long(BALANCE_FIELD) ?: (assignedMinor() + activityMinor())

internal fun JsonObject.isIncomeGroup(): Boolean? = flag(IS_INCOME_COLUMN) ?: flag(IS_INCOME_FIELD)

internal fun JsonObject.isHiddenCategory(): Boolean = flag(HIDDEN_FIELD) == true || flag(DELETED_FIELD) == true
