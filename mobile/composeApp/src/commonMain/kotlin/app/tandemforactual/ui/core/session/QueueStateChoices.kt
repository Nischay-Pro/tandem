package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText

/** The queued edits that stay behind one waiting for a choice, so they still follow it whichever version the person keeps. */
internal fun BudgetReorderQueueState.heldMoves(): Set<QueuedBudgetReorder> {
    if (awaitingChoice.isEmpty()) return emptySet()
    val ahead = awaitingChoice.toMutableList()
    return moves.filterTo(mutableSetOf()) { move -> ahead.any(move::staysBehind).also { held -> if (held) ahead += move } }
}

/**
 * Puts the first edit that can go ahead of the held ones, in a budget [canSend] accepts; null when there is none, or the
 * first edit can go already. The held ones keep their order.
 */
internal fun BudgetReorderQueueState.withUnheldFirst(canSend: (QueuedBudgetReorder) -> Boolean): BudgetReorderQueueState? {
    val held = heldMoves()
    if (moves.firstOrNull() !in held) return null
    val next = moves.firstOrNull { it !in held && !it.isWaitingForPassword() && canSend(it) } ?: return null
    return copy(moves = listOf(next) + (moves - next))
}

/**
 * Takes [move] from the head of the queue after another device's newer change stopped it. It waits for a choice with
 * [message], unless a later edit already takes it back or sets the same thing with no edit in between working from it;
 * then nobody needs to be asked.
 */
internal fun BudgetReorderQueueState.stopForNewerChange(
    move: QueuedBudgetReorder,
    message: UiText,
): BudgetReorderQueueState {
    val undone = moves.filter { it != move && it.takesBack(move) }
    val later = moves.drop(moves.indexOf(move) + 1)
    val replacedAt = later.indexOfFirst { it.replaces(move) }
    val settled = undone.isNotEmpty() || (replacedAt >= 0 && later.take(replacedAt).none { it.buildsOn(move) })
    val stopped = failHead(move, message.takeUnless { settled })
    val without = undone.fold(stopped) { queue, undo -> queue.withdraw(undo) }
    return if (settled) without else without.copy(awaitingChoice = awaitingChoice + move)
}

internal fun BudgetReorderQueueState.withoutChoice(operationId: String): BudgetReorderQueueState =
    copy(awaitingChoice = awaitingChoice.filterNot { it.operationId == operationId })

/** The edits waiting for a choice that one of [added] sets again or takes back, which answers them. */
internal fun BudgetReorderQueueState.answeredBy(added: List<QueuedBudgetReorder>): List<QueuedBudgetReorder> =
    awaitingChoice.filter { choice -> added.any { it.replaces(choice) || it.takesBack(choice) } }

/** Queues [chosen], the person's own version of the edit that waited as [operationId], ahead of the edits held behind it. */
internal fun BudgetReorderQueueState.enqueueChosen(
    operationId: String,
    chosen: QueuedBudgetReorder,
): BudgetReorderQueueState {
    val held = heldMoves()
    val index = moves.indexOfFirst { it in held && it.staysBehind(chosen) }
    val queued = withoutChoice(operationId).enqueue(chosen)
    if (index < 0) return queued
    return queued.copy(moves = moves.take(index) + queued.moves.last() + moves.drop(index))
}
