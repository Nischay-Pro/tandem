package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.MoveMoneyRequest

/** From, to and amount the move-money sheet opens with; covering overspending draws on the category with the most left. */
internal data class MoveMoneyPreset(
    val fromId: String,
    val toId: String,
    val amountMinor: Long?,
)

internal fun moveMoneyPreset(
    request: MoveMoneyRequest,
    category: LiveCategorySummary,
    candidates: List<LiveCategorySummary>,
): MoveMoneyPreset {
    val others = candidates.filter { it.id != category.id }
    if (request.fromId != null || request.toId != null) {
        val known = (candidates.map { it.id } + category.id).toSet()
        val named = request.toId?.takeIf { it in known }
        val fallbackFrom = if (named == category.id) others.firstOrNull()?.id.orEmpty() else category.id
        val from = request.fromId?.takeIf { it in known && it != named } ?: fallbackFrom
        val to = named?.takeIf { it != from } ?: (listOf(category) + others).firstOrNull { it.id != from }?.id.orEmpty()
        return MoveMoneyPreset(from, to, request.amountMinor?.takeIf { it > 0L })
    }
    if (request.coverMinor <= 0L) return moveMoneyDefaults(category, candidates)
    val source = others.filter { it.balanceMinor > 0L }.maxByOrNull { it.balanceMinor }
    val amount = source?.balanceMinor?.let { minOf(request.coverMinor, it) } ?: request.coverMinor
    return MoveMoneyPreset(source?.id.orEmpty(), category.id, amount)
}

/**
 * What Move money opens with from a category: an overspent one is covered from the category with the most left, and
 * otherwise its money goes to the most overspent category, as much as covers it.
 */
internal fun moveMoneyDefaults(
    category: LiveCategorySummary,
    candidates: List<LiveCategorySummary>,
): MoveMoneyPreset {
    if (category.balanceMinor < 0L) return moveMoneyPreset(MoveMoneyRequest(-category.balanceMinor), category, candidates)
    val overspent =
        candidates.filter { it.id != category.id && it.balanceMinor < 0L }.minByOrNull { it.balanceMinor }
            ?: return MoveMoneyPreset(category.id, "", null)
    return MoveMoneyPreset(category.id, overspent.id, minOf(-overspent.balanceMinor, category.balanceMinor).takeIf { it > 0L })
}
