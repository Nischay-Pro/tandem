package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.holdBudgetForNextMonth
import app.tandemforactual.ui.core.session.budget.moveBudgetMoney
import app.tandemforactual.ui.core.session.budget.resetBudgetHold
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryAmount
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem

/** Stands for To budget on either side of Move money. */
internal const val TO_BUDGET_ID = "to-budget"

/** Where a budget change is sent: one budget's month, unlocked with its password if it's encrypted. */
internal class BudgetMonthTarget(
    val budgetId: String,
    val month: String,
    val encryptionPassword: String?,
)

/** A move between two categories, or to or from To budget, which only changes the category's assigned amount. */
internal sealed interface MoneyMove {
    fun reversed(): MoneyMove

    data class Between(
        val fromId: String,
        val toId: String,
        val amountMinor: Long,
    ) : MoneyMove {
        override fun reversed() = Between(toId, fromId, amountMinor)
    }

    data class SetAssigned(
        val categoryId: String,
        val amountMinor: Long,
        val previousMinor: Long,
    ) : MoneyMove {
        override fun reversed() = SetAssigned(categoryId, previousMinor, amountMinor)
    }
}

/** The change Move money makes, or null while the two sides or the amount aren't usable yet. */
internal fun moneyMove(
    fromId: String,
    toId: String,
    amountMinor: Long?,
    assignedOf: (String) -> Long?,
): MoneyMove? {
    if (amountMinor == null || amountMinor <= 0L || fromId.isBlank() || toId.isBlank() || fromId == toId) return null
    return when {
        fromId == TO_BUDGET_ID -> assignedOf(toId)?.let { MoneyMove.SetAssigned(toId, it + amountMinor, it) }
        toId == TO_BUDGET_ID -> assignedOf(fromId)?.let { MoneyMove.SetAssigned(fromId, it - amountMinor, it) }
        else -> MoneyMove.Between(fromId, toId, amountMinor)
    }
}

/** Queues [move] like any other budget change, so it syncs, and its undo, the same way. */
internal suspend fun TandemMobileSession.applyMoneyMove(
    target: BudgetMonthTarget,
    move: MoneyMove,
): Boolean =
    when (move) {
        is MoneyMove.Between -> {
            budgetEdits.moveBudgetMoney(
                target.budgetId,
                target.month,
                move.fromId,
                move.toId,
                move.amountMinor,
                target.encryptionPassword,
            )
        }

        is MoneyMove.SetAssigned -> {
            budgetEdits.setBudgetCategoryAmount(target.budgetId, move.categoryId, target.month, move.amountMinor, target.encryptionPassword)
        }
    }

/** Puts the amount held for next month back to [heldMinor], releasing it all first so the hold isn't limited by the change. */
internal suspend fun TandemMobileSession.restoreHeldAmount(
    target: BudgetMonthTarget,
    heldMinor: Long,
): Boolean {
    if (!budgetEdits.resetBudgetHold(target.budgetId, target.month, target.encryptionPassword)) return false
    return heldMinor <= 0L || budgetEdits.holdBudgetForNextMonth(target.budgetId, target.month, heldMinor, target.encryptionPassword)
}

/** Either side of Move money: To budget first, then each category under its group, with what each has available. */
internal class MoveMoneyChoices(
    categories: List<Pair<String, LiveCategorySummary>>,
    toBudgetMinor: Long?,
    toBudgetLabel: String,
) {
    private val byId = categories.associate { (_, category) -> category.id to category }
    private val items =
        listOf(SelectorItem(TO_BUDGET_ID, toBudgetLabel, toBudgetMinor)) + categories.map { (_, category) -> category.choice() }
    private val groups =
        categories
            .groupBy({ it.first }, { it.second.choice() })
            .map { (name, choices) -> SelectorGroup(name, choices, key = "move-group:$name", searchByTitle = true) }

    fun item(id: String): SelectorItem? = items.firstOrNull { it.id == id }

    fun assigned(id: String): Long? = byId[id]?.assignedMinor

    /** Every choice but [id], which the other side already holds. */
    fun excluding(id: String): Pair<List<SelectorItem>, List<SelectorGroup>> =
        items.filter { it.id != id } to
            groups.mapNotNull { group ->
                group.items
                    .filter { it.id != id }
                    .takeIf { it.isNotEmpty() }
                    ?.let { group.copy(items = it) }
            }

    private fun LiveCategorySummary.choice() = SelectorItem(id, name, balanceMinor)
}
