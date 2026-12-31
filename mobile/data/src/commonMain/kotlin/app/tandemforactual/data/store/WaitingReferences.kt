package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val NAMING_TYPES = listOf(TRANSACTION_RECORD_TYPE, BUDGET_MUTATION_RECORD_TYPE, SCHEDULE_ACTION_RECORD_TYPE)
private val UNRESOLVED = setOf("queued", "sending", "uncertain", "conflict")

/**
 * Every id and other text the changes still waiting on this device name, so that undo doesn't delete what they are about
 * to use; null when one of them can't be read.
 */
suspend fun LocalBudgetRepository.textsNamedByWaitingWrites(budgetId: String): Set<String>? {
    val waiting = mutableListOf<OutboxOperationEntity>()
    NAMING_TYPES.forEach { type ->
        forEachPendingWrite(budgetId, type) { write ->
            if (write.status in UNRESOLVED && write.action != LocalWriteAction.DELETE.name) waiting += write
        }
    }
    return try {
        val named = mutableSetOf<String>()
        waiting.forEach { write ->
            named += write.recordId
            listOfNotNull(write.patchJson, write.optimisticJson).forEach { Json.parseToJsonElement(it).collectTexts(named) }
        }
        named
    } catch (_: SerializationException) {
        null
    }
}

/** A queued budget change keeps its details as JSON inside a text, which is read in turn. */
private fun JsonElement.collectTexts(into: MutableSet<String>) {
    when (this) {
        is JsonObject -> values.forEach { it.collectTexts(into) }
        is JsonArray -> forEach { it.collectTexts(into) }
        is JsonPrimitive -> if (isString) collectText(content, into)
    }
}

private fun collectText(
    text: String,
    into: MutableSet<String>,
) {
    into += text
    if (text.startsWith("{") || text.startsWith("[")) {
        // A name may start with a bracket without being JSON.
        runCatching { Json.parseToJsonElement(text) }.getOrNull()?.collectTexts(into)
    }
}
