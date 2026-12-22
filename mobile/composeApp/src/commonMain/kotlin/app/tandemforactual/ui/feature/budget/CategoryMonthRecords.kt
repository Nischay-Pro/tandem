package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.ui.core.ACTIVITY_FIELD
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.SPENT_FIELD
import app.tandemforactual.ui.core.YEAR_LENGTH
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Money spent in one category in an Actual budget month record, or null when the category isn't there. */
internal fun categorySpendingInMonth(
    budgetMonthJson: String?,
    categoryId: String,
): Long? {
    val category = monthCategory(budgetMonthJson, categoryId) ?: return null
    val activity =
        (category[SPENT_FIELD] as? JsonPrimitive)?.longOrNull ?: (category[ACTIVITY_FIELD] as? JsonPrimitive)?.longOrNull ?: return null
    return (-activity).coerceAtLeast(0)
}

/** What one category was assigned in an Actual budget month record, or null when the category isn't there. */
internal fun categoryAssignedInMonth(
    budgetMonthJson: String?,
    categoryId: String,
): Long? {
    val category = monthCategory(budgetMonthJson, categoryId) ?: return null
    return (category[BUDGETED_FIELD] as? JsonPrimitive)?.longOrNull ?: (category[ASSIGNED_FIELD] as? JsonPrimitive)?.longOrNull
}

private fun monthCategory(
    budgetMonthJson: String?,
    categoryId: String,
): JsonObject? {
    val month = budgetMonthJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
    return (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .flatMap { (it[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { category -> category as? JsonObject } }
        .firstOrNull { (it[ID_FIELD] as? JsonPrimitive)?.contentOrNull == categoryId }
}

internal fun previousMonthId(monthId: String): String? {
    val year = monthId.substringBefore('-').toIntOrNull() ?: return null
    val month = monthId.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..MONTHS_PER_YEAR } ?: return null
    return if (month ==
        1
    ) {
        "${(year - 1).toString().padStart(YEAR_LENGTH, '0')}-$MONTHS_PER_YEAR"
    } else {
        "$year-${(month - 1).toString().padStart(2, '0')}"
    }
}
