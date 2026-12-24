package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.session_save_across_categories
import app.tandemforactual.ui.generated.resources.session_save_includes_waiting
import app.tandemforactual.ui.generated.resources.session_save_left
import app.tandemforactual.ui.generated.resources.session_save_over_budget
import app.tandemforactual.ui.generated.resources.session_save_over_by
import app.tandemforactual.ui.generated.resources.session_save_saved
import app.tandemforactual.ui.generated.resources.session_save_within_budget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a transaction puts in one category: its signed amount in a budget month (`yyyy-MM`). */
internal data class CategoryEntry(
    val categoryId: String,
    val month: String,
    val amountMinor: Long,
)

internal data class CategorySaveFeedback(
    val title: UiText,
    val text: UiText,
    val over: Boolean,
    val detail: UiText?,
)

/** The category a save is reported against, the one holding the most money, and how many other categories it touched. */
internal fun mainCategory(entries: List<CategoryEntry>): Pair<CategoryEntry, Int>? {
    val byCategory = entries.filter { it.categoryId.isNotBlank() }.groupBy { it.categoryId }
    val main = byCategory.values.maxByOrNull { lines -> lines.sumOf { kotlin.math.abs(it.amountMinor) } }?.first() ?: return null
    return main to byCategory.size - 1
}

/** How much a save moved [categoryId]'s money in [month]: what is there now less what was there before. */
internal fun categoryChange(
    categoryId: String,
    month: String,
    before: List<CategoryEntry>,
    after: List<CategoryEntry>,
): Long {
    fun List<CategoryEntry>.total() = filter { it.categoryId == categoryId && it.month == month }.sumOf { it.amountMinor }
    return after.total() - before.total()
}

/** A category's balance in a budget-month record, or null when the month doesn't list it. */
internal fun categoryMonthBalance(
    monthJson: String?,
    categoryId: String,
): Long? {
    val month = monthJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
    return (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
        .orEmpty()
        .asSequence()
        .mapNotNull { it as? JsonObject }
        .flatMap { (it[CATEGORIES_FIELD] as? JsonArray).orEmpty().asSequence() }
        .mapNotNull { it as? JsonObject }
        .firstOrNull { (it[ID_FIELD] as? JsonPrimitive)?.contentOrNull == categoryId }
        ?.let { (it[BALANCE_FIELD] as? JsonPrimitive)?.longOrNull }
}

/**
 * The category's balance once the save is in: the refreshed month when a sync already brought it back, otherwise the
 * balance before plus the change, which is still waiting to sync. The flag says whether it is that estimate.
 */
internal fun balanceAfterSave(
    categoryId: String,
    beforeJson: String?,
    afterJson: String?,
    changeMinor: Long,
): Pair<Long, Boolean>? {
    val after = categoryMonthBalance(afterJson, categoryId)
    if (after != null && afterJson != beforeJson) return after to false
    val before = categoryMonthBalance(beforeJson, categoryId) ?: return null
    return before + changeMinor to (changeMinor != 0L)
}

/** The confirmation shown after a save; it says "over" in words, so it never relies on colour, and hides amounts when asked. */
internal fun categorySaveFeedback(
    categoryName: String,
    otherCategories: Int,
    balanceMinor: Long,
    estimated: Boolean,
    hideAmounts: Boolean,
    monthPhrase: UiText,
    format: (Long) -> String,
    account: Pair<String, Long>? = null,
): CategorySaveFeedback {
    val over = balanceMinor < 0
    val text =
        when {
            hideAmounts && over -> uiText(Res.string.session_save_over_budget, named(categoryName), monthPhrase)
            hideAmounts -> uiText(Res.string.session_save_within_budget, named(categoryName), monthPhrase)
            over -> uiText(Res.string.session_save_over_by, named(categoryName), format(-balanceMinor), monthPhrase)
            else -> uiText(Res.string.session_save_left, named(categoryName), format(balanceMinor), monthPhrase)
        }
    val parts =
        listOfNotNull(
            account?.takeUnless { hideAmounts }?.let { (name, balance) -> uiText(Res.string.session_dot_pair, name, format(balance)) },
            uiText(Res.string.session_save_includes_waiting).takeIf { estimated },
        )
    return CategorySaveFeedback(
        title =
            if (otherCategories > 0) {
                pluralUiText(Res.plurals.session_save_across_categories, otherCategories + 1, otherCategories + 1)
            } else {
                uiText(Res.string.session_save_saved)
            },
        text = text,
        over = over,
        detail = parts.reduceOrNull { first, second -> uiText(Res.string.session_dot_pair, first, second) },
    )
}
