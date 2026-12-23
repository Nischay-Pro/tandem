package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.monthWalkStart as queuedMonthWalkStart
import app.tandemforactual.data.queued.pendingCategoryTransfers as queuedCategoryTransfers
import app.tandemforactual.data.queued.queuedEditKind
import app.tandemforactual.data.queued.walkMonths as queuedWalkMonths
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import kotlinx.serialization.json.JsonObject

/** [this] as the shared month walk reads queued edits: only the ones that change budget figures, in queue order. */
internal fun List<QueuedBudgetReorder>.queuedEdits(): List<QueuedBudgetEdit> =
    mapNotNull { move ->
        queuedEditKind(move.kind.name)?.let {
            QueuedBudgetEdit(
                kind = it,
                itemId = move.itemId,
                targetId = move.targetId,
                payload = parseQueuePayload(move.payloadJson),
                operationId = move.operationId,
                groupId = move.parentGroupId,
                name = move.name,
                income = move.isIncome,
            )
        }
    }

/** The first month the walk for [monthId] needs, or null when no queued edit or waiting [activity] reaches it from an earlier month. */
internal fun monthWalkStart(
    mutations: List<QueuedBudgetReorder>,
    monthId: String,
    activity: WaitingActivity = WaitingActivity(),
): String? = queuedMonthWalkStart(mutations.queuedEdits(), monthId, activity)

/** The months of [history] the walk for [monthId] needs, oldest first, then [month] itself. */
internal fun walkMonths(
    history: List<BudgetRecordEntity>,
    monthId: String,
    month: JsonObject,
    mutations: List<QueuedBudgetReorder>,
): List<Pair<String, JsonObject>> = queuedWalkMonths(history, monthId, month, mutations.queuedEdits(), WaitingActivity())

/** Where each category's transactions go once the queued deletes sync; [groupOf] is each category's group. */
internal fun pendingCategoryTransfers(
    moves: List<QueuedBudgetReorder>,
    groupOf: Map<String, String>,
): Map<String, String> = queuedCategoryTransfers(moves.queuedEdits(), groupOf)
