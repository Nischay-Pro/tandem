package app.tandemforactual.ui.core.session

import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.queued.budgetMutationOperationOrder
import app.tandemforactual.data.queued.orderBudgetMutations
import app.tandemforactual.ui.core.BASE_ORDER_FIELD
import app.tandemforactual.ui.core.BUDGET_ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_FIELD
import app.tandemforactual.ui.core.KIND_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal fun encodeBudgetReorderQueue(state: BudgetReorderQueueState): String =
    buildJsonObject {
        put("waitingForConnection", state.waitingForConnection)
        put(
            "moves",
            buildJsonArray {
                state.moves.forEach { move ->
                    add(
                        buildJsonObject {
                            put(BUDGET_ID_FIELD, move.budgetId)
                            put("operationId", move.operationId)
                            put("scopeId", move.scopeId)
                            put(KIND_FIELD, move.kind.name)
                            put("itemId", move.itemId)
                            put("targetId", move.targetId?.let(::JsonPrimitive) ?: JsonNull)
                            put("desiredOrder", buildJsonArray { move.desiredOrder.forEach { add(JsonPrimitive(it)) } })
                            put(BASE_ORDER_FIELD, buildJsonArray { move.baseOrder.forEach { add(JsonPrimitive(it)) } })
                            put(NAME_FIELD, move.name?.let(::JsonPrimitive) ?: JsonNull)
                            put(IS_INCOME_FIELD, move.isIncome)
                            put("parentGroupId", move.parentGroupId?.let(::JsonPrimitive) ?: JsonNull)
                            put("refreshOnly", move.refreshOnly)
                            put("refreshBeforeSend", move.refreshBeforeSend)
                            put("requiresEncryptionPassword", move.requiresEncryptionPassword || move.encryptionPassword != null)
                            put("payloadJson", move.payloadJson?.let(::JsonPrimitive) ?: JsonNull)
                            put(EDITED_AT_FIELD, move.editedAtEpochMs?.let(::JsonPrimitive) ?: JsonNull)
                            put(UNDOES_FIELD, move.undoes?.let(::JsonPrimitive) ?: JsonNull)
                        },
                    )
                }
            },
        )
        put("categoryGroupIdAliases", encodeAliases(state.categoryGroupIdAliases))
        put("categoryIdAliases", encodeAliases(state.categoryIdAliases))
    }.toString()

internal fun encodeBudgetReorderQueueMetadata(state: BudgetReorderQueueState): String =
    buildJsonObject {
        put("waitingForConnection", state.waitingForConnection)
        put("categoryGroupIdAliases", encodeAliases(state.categoryGroupIdAliases))
        put("categoryIdAliases", encodeAliases(state.categoryIdAliases))
        put("operationOrder", buildJsonArray { state.moves.forEach { add(JsonPrimitive(it.operationId)) } })
    }.toString()

internal fun decodeBudgetReorderQueueOperationOrder(encoded: String?): List<String> = budgetMutationOperationOrder(encoded)

internal fun <T> orderBudgetMutationQueueItems(
    items: List<T>,
    operationOrder: List<String>,
    operationId: (T) -> String,
    createdAtEpochMs: (T) -> Long,
): List<T> = orderBudgetMutations(items, operationOrder, operationId, createdAtEpochMs)

internal fun decodeBudgetReorderQueue(encoded: String?): BudgetReorderQueueState {
    val body =
        encoded?.let {
            runCatching {
                kotlinx.serialization.json.Json
                    .parseToJsonElement(it)
                    .jsonObject
            }.getOrNull()
        }
            ?: return BudgetReorderQueueState()
    val moves = (body["moves"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::decodeQueuedMove) }.orEmpty()
    val reconstructed = moves.fold(BudgetReorderQueueState()) { current, move -> current.enqueue(move) }
    return reconstructed.copy(
        categoryGroupIdAliases = decodeAliases(body["categoryGroupIdAliases"]),
        categoryIdAliases = decodeAliases(body["categoryIdAliases"]),
        waitingForConnection = (body["waitingForConnection"] as? JsonPrimitive)?.booleanOrNull ?: false,
    )
}

private fun decodeQueuedMove(move: JsonObject): QueuedBudgetReorder? {
    val budgetId = move.queueString(BUDGET_ID_FIELD) ?: return null
    val scopeId = move.queueString("scopeId") ?: return null
    val kind = move.queueString(KIND_FIELD)?.let { runCatching { BudgetReorderKind.valueOf(it) }.getOrNull() } ?: return null
    val itemId = move.queueString("itemId") ?: return null
    return QueuedBudgetReorder(
        budgetId = budgetId,
        scopeId = scopeId,
        kind = kind,
        itemId = itemId,
        targetId = move.queueString("targetId"),
        desiredOrder = move.queueStrings("desiredOrder"),
        encryptionPassword = null,
        baseOrder = move.queueStrings(BASE_ORDER_FIELD),
        name = move.queueString(NAME_FIELD),
        isIncome = move.queueFlag(IS_INCOME_FIELD),
        parentGroupId = move.queueString("parentGroupId"),
        refreshOnly = move.queueFlag("refreshOnly"),
        refreshBeforeSend = move.queueFlag("refreshBeforeSend"),
        requiresEncryptionPassword = move.queueFlag("requiresEncryptionPassword"),
        payloadJson = move.queueString("payloadJson"),
        operationId = move.queueString("operationId") ?: Uuid.random().toString(),
        editedAtEpochMs = (move[EDITED_AT_FIELD] as? JsonPrimitive)?.longOrNull,
        undoes = move.queueString(UNDOES_FIELD),
    )
}

private const val EDITED_AT_FIELD = "editedAtEpochMs"

private const val UNDOES_FIELD = "undoes"

private fun encodeAliases(aliases: Map<String, String>): JsonArray =
    buildJsonArray {
        aliases.forEach { (localId, serverId) ->
            add(
                buildJsonObject {
                    put("localId", localId)
                    put("serverId", serverId)
                },
            )
        }
    }

private fun decodeAliases(value: kotlinx.serialization.json.JsonElement?): Map<String, String> =
    (value as? JsonArray)
        ?.mapNotNull { element ->
            val alias = element as? JsonObject ?: return@mapNotNull null
            val localId = alias.queueString("localId") ?: return@mapNotNull null
            val serverId = alias.queueString("serverId") ?: return@mapNotNull null
            localId to serverId
        }?.toMap()
        .orEmpty()

private fun JsonObject.queueString(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.queueStrings(name: String): List<String> =
    (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun JsonObject.queueFlag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull ?: false
