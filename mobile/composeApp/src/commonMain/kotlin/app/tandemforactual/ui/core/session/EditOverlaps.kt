package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.state.stringValue

/** Kinds that set one thing of one item, so a later one leaves nothing of an earlier one. Hiding and showing are the same thing. */
private val singleThings =
    mapOf(
        BudgetReorderKind.SET_CATEGORY_AMOUNT to "amount",
        BudgetReorderKind.SET_CATEGORY_CARRYOVER to "rollover",
        BudgetReorderKind.SET_CATEGORY_NOTE to "note",
        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE to "note",
        BudgetReorderKind.SET_ACCOUNT_NOTE to "note",
        BudgetReorderKind.SET_MONTH_NOTE to "note",
        BudgetReorderKind.RENAME_CATEGORY to "name",
        BudgetReorderKind.RENAME_CATEGORY_GROUP to "name",
        BudgetReorderKind.RENAME_ACCOUNT to "name",
        BudgetReorderKind.RENAME_PAYEE to "name",
        BudgetReorderKind.HIDE_CATEGORY to "hidden",
        BudgetReorderKind.SHOW_CATEGORY to "hidden",
        BudgetReorderKind.HIDE_CATEGORY_GROUP to "hidden",
        BudgetReorderKind.SHOW_CATEGORY_GROUP to "hidden",
        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP to "group",
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY to "default category",
    )

/** Kinds that write several of a month's amounts, or work them out from the others. */
private val monthWideKinds =
    setOf(
        BudgetReorderKind.COPY_BUDGET_MONTH,
        BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
        BudgetReorderKind.APPLY_GOAL_TEMPLATES,
        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH,
        BudgetReorderKind.RESET_BUDGET_HOLD,
        BudgetReorderKind.RESET_INCOME_CARRYOVER,
        BudgetReorderKind.MOVE_BUDGET_MONEY,
    )

/** Kinds that also read the months before theirs. */
private val readsEarlierMonths = setOf(BudgetReorderKind.COPY_BUDGET_MONTH, BudgetReorderKind.APPLY_GOAL_TEMPLATES)

private val singleAmountKinds = setOf(BudgetReorderKind.SET_CATEGORY_AMOUNT, BudgetReorderKind.SET_CATEGORY_CARRYOVER)

private fun QueuedBudgetReorder.monthId(): String? = payloadJson?.let(::parseQueuePayload)?.stringValue(MONTH_FIELD)

/** Whether this edit, made after [earlier], sets the same single thing, so nothing of [earlier] would be left. */
internal fun QueuedBudgetReorder.replaces(earlier: QueuedBudgetReorder): Boolean =
    kind in singleThings &&
        singleThings[kind] == singleThings[earlier.kind] &&
        budgetId == earlier.budgetId &&
        itemId == earlier.itemId &&
        monthId() == earlier.monthId()

/** Whether this edit, made after [earlier], has to stay behind it: both touch a month's amounts, and one of them writes several. */
internal fun QueuedBudgetReorder.staysBehind(earlier: QueuedBudgetReorder): Boolean {
    val amountKinds = monthWideKinds + singleAmountKinds
    if (budgetId != earlier.budgetId || kind !in amountKinds || earlier.kind !in amountKinds) return false
    val month = monthId() ?: return false
    val earlierMonth = earlier.monthId() ?: return false
    val sameMonth = month == earlierMonth && (kind in monthWideKinds || earlier.kind in monthWideKinds)
    return sameMonth || (kind in readsEarlierMonths && month > earlierMonth)
}

/** Whether taking [edit] out would leave this later one working from amounts it no longer has. */
internal fun QueuedBudgetReorder.buildsOn(edit: QueuedBudgetReorder): Boolean = replaces(edit) || staysBehind(edit)

/** Whether this edit takes [edit] back. */
internal fun QueuedBudgetReorder.takesBack(edit: QueuedBudgetReorder): Boolean =
    undoes == edit.operationId ||
        (
            kind == BudgetReorderKind.RESTORE_CATEGORY && edit.kind == BudgetReorderKind.DELETE_CATEGORY &&
                budgetId == edit.budgetId && itemId == edit.itemId
        )
