package app.tandemforactual.data.queued

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The queued budget edits that change a month's figures once they sync, named as Tandem's queue names them. */
enum class QueuedEditKind {
    SET_CATEGORY_AMOUNT,
    SET_CATEGORY_CARRYOVER,
    APPLY_BUDGET_TEMPLATE,
    APPLY_GOAL_TEMPLATES,
    COPY_BUDGET_MONTH,
    MOVE_BUDGET_MONEY,
    HOLD_BUDGET_NEXT_MONTH,
    RESET_BUDGET_HOLD,
    RESET_INCOME_CARRYOVER,
    CREATE_CATEGORY_GROUP,
    REFRESH_CATEGORY_GROUP_CREATE,
    CREATE_CATEGORY,
    REFRESH_CATEGORY_CREATE,
    MOVE_CATEGORY_TO_GROUP,
    DELETE_CATEGORY,
    DELETE_CATEGORY_GROUP,
    RESTORE_CATEGORY,
    HIDE_CATEGORY,
    SHOW_CATEGORY,
    HIDE_CATEGORY_GROUP,
    SHOW_CATEGORY_GROUP,
}

/**
 * One queued budget edit: [itemId] is the category or group it changes, [targetId] a delete's transfer category and
 * [payload] what the edit sends. [operationId] tells edits apart. [groupId] is the group a new or moved category goes
 * in, and [name] and [income] what a new group is called and whether it holds income.
 */
data class QueuedBudgetEdit(
    val kind: QueuedEditKind,
    val itemId: String,
    val targetId: String?,
    val payload: JsonObject?,
    val operationId: String,
    val groupId: String? = null,
    val name: String? = null,
    val income: Boolean = false,
) {
    val month: String? get() = payload?.text(MONTH_FIELD)
}

/** The kind Tandem's queue calls [name], or null for an edit that leaves budget figures alone. */
fun queuedEditKind(name: String): QueuedEditKind? = QueuedEditKind.entries.firstOrNull { it.name == name }

internal val deleteKinds = setOf(QueuedEditKind.DELETE_CATEGORY, QueuedEditKind.DELETE_CATEGORY_GROUP)

/** The queued edits as they'll stand once they all sync, without the ones [undoneDeletes] names. */
fun List<QueuedBudgetEdit>.withoutUndoneDeletes(): List<QueuedBudgetEdit> {
    val undone = undoneDeletes()
    return filterNot { it.operationId in undone }
}

/**
 * The operations of one budget's queue that change nothing once they all sync: a category restore queued behind that
 * category's delete takes the delete back, budget transfer and all.
 */
fun List<QueuedBudgetEdit>.undoneDeletes(): Set<String> {
    val undone = mutableSetOf<String>()
    forEachIndexed { index, restore ->
        if (restore.kind != QueuedEditKind.RESTORE_CATEGORY) return@forEachIndexed
        val delete =
            take(index).lastOrNull {
                it.kind == QueuedEditKind.DELETE_CATEGORY && it.itemId == restore.itemId && it.operationId !in undone
            } ?: return@forEachIndexed
        undone += delete.operationId
        undone += restore.operationId
    }
    return undone
}

/** The budget edit a saved queue entry, [encoded] as the queue writes one move, holds; null when it changes no figures. */
fun queuedBudgetEdit(
    operationId: String,
    encoded: String?,
): QueuedBudgetEdit? {
    val move = parseObject(encoded)?.objects(MOVES_FIELD)?.singleOrNull() ?: return null
    val kind = move.text(KIND_FIELD)?.let(::queuedEditKind) ?: return null
    val itemId = move.text(ITEM_ID_FIELD) ?: return null
    return QueuedBudgetEdit(
        kind = kind,
        itemId = itemId,
        targetId = move.text(TARGET_ID_FIELD),
        payload = parseObject(move.text(PAYLOAD_JSON_FIELD)),
        operationId = operationId,
        groupId = move.text(PARENT_GROUP_ID_FIELD),
        name = move.text(NAME_FIELD),
        income = move.flag(IS_INCOME_FIELD) == true,
    )
}

/** The operation ids in the order the queue's [metadataJson] keeps them. */
fun budgetMutationOperationOrder(metadataJson: String?): List<String> =
    (parseObject(metadataJson)?.get(OPERATION_ORDER_FIELD) as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty()

/** [items] in queue order: as [operationOrder] lists them, then the rest oldest first. */
fun <T> orderBudgetMutations(
    items: List<T>,
    operationOrder: List<String>,
    operationId: (T) -> String,
    createdAtEpochMs: (T) -> Long,
): List<T> {
    val sequenceById = operationOrder.withIndex().associate { it.value to it.index }
    return items.sortedWith(
        compareBy<T> { sequenceById[operationId(it)] ?: Int.MAX_VALUE }
            .thenBy(createdAtEpochMs)
            .thenBy(operationId),
    )
}
