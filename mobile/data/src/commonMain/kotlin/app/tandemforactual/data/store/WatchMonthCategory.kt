package app.tandemforactual.data.store

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** An expense category in one budget month, with its budgeted, spent and balance in minor units. */
data class WatchMonthCategory(
    val id: String,
    val name: String,
    val group: String,
    val budgetedMinor: Long,
    val spentMinor: Long,
    val balanceMinor: Long,
)

/** Expense categories in budget order; income and hidden groups and categories are left out. */
fun watchMonthCategories(month: JsonObject): List<WatchMonthCategory> =
    (month["categoryGroups"] as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .filterNot { it.flag("is_income") || it.flag("hidden") }
        .flatMap { group ->
            (group["categories"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { category -> category to group } }
        }.filterNot { (category, _) -> category.flag("is_income") || category.flag("hidden") }
        .mapNotNull { (category, group) ->
            WatchMonthCategory(
                id = category.text("id") ?: return@mapNotNull null,
                name = category.text("name") ?: return@mapNotNull null,
                group = group.text("name").orEmpty(),
                budgetedMinor = category.long("budgeted") ?: 0,
                spentMinor = -(category.long("spent") ?: 0),
                balanceMinor = category.long("balance") ?: 0,
            )
        }

/** The watch's categories: its own pins, else the budget's pins, else every category with money budgeted. */
fun watchShownCategories(
    categories: List<WatchMonthCategory>,
    preferences: Map<String, String>,
    budgetId: String,
): List<WatchMonthCategory> {
    val byId = categories.associateBy { it.id }
    val budgetPins =
        preferences["pinnedCategoryIds"]
            .orEmpty()
            .split('\u001f')
            .mapNotNull { pin ->
                when {
                    pin.startsWith("$budgetId:") -> pin.removePrefix("$budgetId:")
                    ':' in pin -> null
                    else -> pin
                }
            }
    val chosen =
        WatchSettings
            .from(preferences)
            .pinnedCategoryIds
            .ifEmpty { budgetPins }
            .mapNotNull(byId::get)
    return chosen.ifEmpty { categories.filter { it.budgetedMinor != 0L } }.take(MAX_WATCH_CATEGORIES)
}

/** How much of the budgeted amount is spent, as a whole percent; spending with nothing budgeted counts as all of it. */
fun watchSpentPercent(
    budgetedMinor: Long,
    spentMinor: Long,
): Int =
    when {
        budgetedMinor > 0 -> (spentMinor.coerceAtLeast(0) * PERCENT / budgetedMinor).coerceAtMost(MAX_SHOWN_PERCENT).toInt()
        spentMinor > 0 -> PERCENT
        else -> 0
    }

private const val PERCENT = 100

private const val MAX_SHOWN_PERCENT = 999L

private fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

internal fun watchCategory(
    category: WatchMonthCategory,
    money: (Long) -> String?,
    transactions: List<WatchTransaction>,
): WatchCategory {
    val left = money(category.balanceMinor)
    return WatchCategory(
        id = category.id,
        name = category.name,
        left = left,
        overspent = left != null && category.balanceMinor < 0,
        spentPercent = left?.let { watchSpentPercent(category.budgetedMinor, category.spentMinor) },
        budgeted = money(category.budgetedMinor),
        spent = money(category.spentMinor),
        transactions = transactions,
    )
}
