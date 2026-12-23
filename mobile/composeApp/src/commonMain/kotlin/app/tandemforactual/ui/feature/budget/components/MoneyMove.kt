package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.queued.toBudgetCap
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.holdBudgetForNextMonth
import app.tandemforactual.ui.core.session.budget.moveBudgetMoney
import app.tandemforactual.ui.core.session.budget.resetBudgetHold
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryAmount
import app.tandemforactual.ui.core.session.budget.undoBudgetMoneyMove
import app.tandemforactual.ui.core.session.budget.undoEdit
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem

/** Where a budget change is sent: one budget's month, unlocked with its password if it's encrypted. */
internal class BudgetMonthTarget(
    val budgetId: String,
    val month: String,
    val encryptionPassword: String?,
)

/** A change to assigned amounts: Move money, or a category's assigned amount set directly. */
internal sealed interface MoneyMove {
    /** The change that puts both sides back to exactly what they had assigned before this one. */
    fun undo(): MoneyMove

    /**
     * A move between two categories, or between one and To budget, which only changes the category's assigned amount.
     * [fromAssignedMinor] and [toAssignedMinor] are what each side had assigned before, and [noteAmount] is the amount as
     * the month's note shows it.
     */
    data class Between(
        val fromId: String,
        val toId: String,
        val amountMinor: Long,
        val fromAssignedMinor: Long,
        val toAssignedMinor: Long,
        val noteAmount: String,
    ) : MoneyMove {
        override fun undo() = Undo(this)
    }

    data class SetAssigned(
        val categoryId: String,
        val amountMinor: Long,
        val previousMinor: Long,
    ) : MoneyMove {
        override fun undo() = SetAssigned(categoryId, previousMinor, amountMinor)
    }

    /** Puts back what [move] changed, and its Reassigned line in the month's note, whatever is available now. */
    data class Undo(
        val move: Between,
    ) : MoneyMove {
        override fun undo() = move
    }
}

/**
 * The change Move money makes, or null while the two sides or the amount aren't usable yet. Like Actual, a move out of
 * To budget moves no more than [toBudgetMinor], so it's null when To budget has nothing left.
 */
internal fun moneyMove(
    fromId: String,
    toId: String,
    requestedMinor: Long?,
    assignedOf: (String) -> Long?,
    toBudgetMinor: Long?,
    formatAmount: (Long) -> String,
): MoneyMove.Between? {
    val amountMinor = if (fromId == TO_BUDGET_ID) requestedMinor?.let { toBudgetCap(it, toBudgetMinor) } else requestedMinor
    if (amountMinor == null || amountMinor <= 0L) return null
    if (fromId.isBlank() || toId.isBlank() || fromId == toId) return null
    val fromAssigned = if (fromId == TO_BUDGET_ID) 0L else assignedOf(fromId)
    val toAssigned = if (toId == TO_BUDGET_ID) 0L else assignedOf(toId)
    return if (fromAssigned == null || toAssigned == null) {
        null
    } else {
        MoneyMove.Between(fromId, toId, amountMinor, fromAssigned, toAssigned, formatAmount(amountMinor))
    }
}

/** How a move's amount is written into the month's note: the app's format, but always with every decimal, since it stays in Actual. */
internal fun noteAmountFormat(settings: BudgetDisplaySettings?): (Long) -> String =
    { minorUnits -> formatCurrency(minorUnits, settings?.copy(hideFraction = false)) }

/** Queues [move] like any other budget change, so it syncs, and its undo, the same way. */
internal suspend fun TandemMobileSession.applyMoneyMove(
    target: BudgetMonthTarget,
    move: MoneyMove,
    identity: EditIdentity = EditIdentity(),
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
                move.noteAmount,
                identity,
            )
        }

        is MoneyMove.SetAssigned -> {
            budgetEdits.setBudgetCategoryAmount(
                target.budgetId,
                move.categoryId,
                target.month,
                move.amountMinor,
                target.encryptionPassword,
                identity,
            )
        }

        is MoneyMove.Undo -> {
            val moved = move.move
            budgetEdits.undoBudgetMoneyMove(
                target.budgetId,
                target.month,
                MovedMoney(moved.fromId, moved.toId, moved.amountMinor, moved.fromAssignedMinor, moved.toAssignedMinor, moved.noteAmount),
                target.encryptionPassword,
                identity,
            )
        }
    }

/** Undoes [move], queued as [operationId]; nothing is sent when Actual never got it. */
internal suspend fun TandemMobileSession.undoMoneyMove(
    target: BudgetMonthTarget,
    move: MoneyMove,
    operationId: String,
): Boolean = budgetQueue.undoEdit(target.budgetId, operationId) { applyMoneyMove(target, move.undo(), it) }

/** Puts the amount held for next month back to [heldMinor], releasing it all first so the hold isn't limited by the change. */
internal suspend fun TandemMobileSession.restoreHeldAmount(
    target: BudgetMonthTarget,
    heldMinor: Long,
    undoes: String? = null,
): Boolean {
    val password = target.encryptionPassword
    if (!budgetEdits.resetBudgetHold(target.budgetId, target.month, password, EditIdentity(undoes = undoes))) return false
    return heldMinor <= 0L ||
        budgetEdits.holdBudgetForNextMonth(target.budgetId, target.month, heldMinor, password, EditIdentity(undoes = undoes))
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

    /** The move from [fromId] to [toId], capped at what To budget has when it's the source. */
    fun move(
        fromId: String,
        toId: String,
        requestedMinor: Long?,
        settings: BudgetDisplaySettings?,
    ): MoneyMove.Between? =
        moneyMove(fromId, toId, requestedMinor, ::assigned, item(TO_BUDGET_ID)?.balanceMinor, noteAmountFormat(settings))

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
