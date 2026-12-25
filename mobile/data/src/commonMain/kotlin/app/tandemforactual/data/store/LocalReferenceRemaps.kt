package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

suspend fun LocalBudgetRepository.saveLocalPayee(
    budgetId: String,
    payeeId: String,
    name: String,
) {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(payeeId, "payeeId")
    require(name.isNotBlank())
    database.withWriteTransaction {
        val dao = database.budgetRecordDao()
        val localJson =
            buildJsonObject {
                put("id", payeeId)
                put("name", name)
            }.toString()
        val existing = dao.find(budgetId, "payee", payeeId)
        if (existing != null) {
            dao.put(existing.copy(localJson = localJson, localDeleted = false, remoteDeleted = false, displayName = name))
        } else {
            dao.put(
                BudgetRecordEntity(
                    budgetId = budgetId,
                    recordType = "payee",
                    recordId = payeeId,
                    remoteJson = null,
                    remoteRevision = null,
                    localJson = localJson,
                    localDeleted = false,
                    remoteDeleted = false,
                    syncGeneration = "local-payee",
                    recordDate = null,
                    accountId = null,
                    categoryId = null,
                    payeeId = null,
                    amountMinor = null,
                    budgetMonth = null,
                    displayName = name,
                ),
            )
        }
    }
}

suspend fun LocalBudgetRepository.remapPendingPayeeReferences(
    budgetId: String,
    temporaryPayeeId: String,
    actualPayeeId: String,
): Int {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(temporaryPayeeId, "temporaryPayeeId")
    requireIdentifier(actualPayeeId, "actualPayeeId")
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val records = database.budgetRecordDao()
        var updatedCount = 0
        outbox
            .findPending(budgetId)
            .filter { it.recordType == "transaction" && it.status == LocalWriteStatus.QUEUED.name.lowercase() }
            .forEach { operation ->
                val patch = rewritePayeeReference(operation.patchJson, temporaryPayeeId, actualPayeeId) ?: return@forEach
                val optimistic = operation.optimisticJson?.let { rewritePayeeReference(it, temporaryPayeeId, actualPayeeId) }
                outbox.put(
                    operation.copy(
                        patchJson = patch,
                        optimisticJson = optimistic,
                        optimisticPayeeId =
                            if (operation.optimisticPayeeId == temporaryPayeeId) actualPayeeId else operation.optimisticPayeeId,
                        updatedAtEpochMs = now(),
                    ),
                )
                val localRecord = records.find(budgetId, "transaction", operation.recordId)
                if (localRecord?.localJson != null && optimistic != null) {
                    records.put(localRecord.copy(localJson = optimistic, payeeId = actualPayeeId))
                }
                updatedCount += 1
            }
        outbox
            .findByRecordType(SCHEDULE_ACTION_RECORD_TYPE)
            .filter { it.budgetId == budgetId && it.status == LocalWriteStatus.QUEUED.name.lowercase() }
            .forEach { operation ->
                val rewritten = rewriteSchedulePayee(operation.patchJson, temporaryPayeeId, actualPayeeId)
                if (rewritten is SchedulePayeeRewrite.Unreadable) {
                    outbox.put(
                        operation.copy(
                            status = LocalWriteStatus.REJECTED.name.lowercase(),
                            lastErrorCode = UNREADABLE_SCHEDULE_ACTION,
                            updatedAtEpochMs = now(),
                        ),
                    )
                }
                if (rewritten is SchedulePayeeRewrite.Changed) {
                    outbox.put(operation.copy(patchJson = rewritten.patch, updatedAtEpochMs = now()))
                    updatedCount += 1
                }
            }
        records.deleteLocalOverlay(budgetId, "payee", temporaryPayeeId)
        rememberCreatedId(budgetId, CreatedRecordKind.PAYEE, temporaryPayeeId, actualPayeeId)
        updatedCount
    }
}

suspend fun LocalBudgetRepository.remapPendingAccountReferences(
    budgetId: String,
    temporaryAccountId: String,
    actualAccountId: String,
): Int {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(temporaryAccountId, "temporaryAccountId")
    requireIdentifier(actualAccountId, "actualAccountId")
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val records = database.budgetRecordDao()
        var updatedCount = 0
        outbox
            .findPending(budgetId)
            .filter { it.recordType == "transaction" && it.status == LocalWriteStatus.QUEUED.name.lowercase() }
            .forEach { operation ->
                val patch = rewriteReference(operation.patchJson, "account", temporaryAccountId, actualAccountId) ?: return@forEach
                val optimistic = operation.optimisticJson?.let { rewriteReference(it, "account", temporaryAccountId, actualAccountId) }
                outbox.put(
                    operation.copy(
                        patchJson = patch,
                        optimisticJson = optimistic,
                        optimisticAccountId =
                            if (operation.optimisticAccountId == temporaryAccountId) actualAccountId else operation.optimisticAccountId,
                        updatedAtEpochMs = now(),
                    ),
                )
                val localRecord = records.find(budgetId, "transaction", operation.recordId)
                if (localRecord?.localJson != null && optimistic != null) {
                    records.put(localRecord.copy(localJson = optimistic, accountId = actualAccountId))
                }
                updatedCount += 1
            }
        records.deleteLocalOverlay(budgetId, "account", temporaryAccountId)
        rememberCreatedId(budgetId, CreatedRecordKind.ACCOUNT, temporaryAccountId, actualAccountId)
        updatedCount
    }
}

/** Replaces a temporary category id in unsent transaction edits after the category is created remotely. */
suspend fun LocalBudgetRepository.remapPendingCategoryReferences(
    budgetId: String,
    temporaryCategoryId: String,
    actualCategoryId: String,
): Int {
    requireIdentifier(budgetId, "budgetId")
    requireIdentifier(temporaryCategoryId, "temporaryCategoryId")
    requireIdentifier(actualCategoryId, "actualCategoryId")
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val records = database.budgetRecordDao()
        var updatedCount = 0
        outbox
            .findPending(budgetId)
            .filter { it.recordType == "transaction" && it.status == LocalWriteStatus.QUEUED.name.lowercase() }
            .forEach { operation ->
                val patch = rewriteCategoryReference(operation.patchJson, temporaryCategoryId, actualCategoryId) ?: return@forEach
                val optimistic = operation.optimisticJson?.let { rewriteCategoryReference(it, temporaryCategoryId, actualCategoryId) }
                outbox.put(
                    operation.copy(
                        patchJson = patch,
                        optimisticJson = optimistic,
                        optimisticCategoryId =
                            if (operation.optimisticCategoryId == temporaryCategoryId) {
                                actualCategoryId
                            } else {
                                operation.optimisticCategoryId
                            },
                        updatedAtEpochMs = now(),
                    ),
                )
                val localRecord = records.find(budgetId, "transaction", operation.recordId)
                if (localRecord?.localJson != null && optimistic != null) {
                    val categoryId = if (localRecord.categoryId == temporaryCategoryId) actualCategoryId else localRecord.categoryId
                    records.put(localRecord.copy(localJson = optimistic, categoryId = categoryId))
                }
                updatedCount += 1
            }
        rememberCreatedId(budgetId, CreatedRecordKind.CATEGORY, temporaryCategoryId, actualCategoryId)
        updatedCount
    }
}

private fun LocalBudgetRepository.rewriteCategoryReference(
    bodyJson: String,
    temporaryCategoryId: String,
    actualCategoryId: String,
): String? =
    runCatching {
        val body = Json.parseToJsonElement(bodyJson).jsonObject
        val own = body["category"]?.let { (it as? JsonPrimitive)?.contentOrNull } == temporaryCategoryId
        val lines = body["subtransactions"] as? JsonArray
        val moved = lines?.map { it.withCategory(temporaryCategoryId, actualCategoryId) }
        if (!own && moved == lines) return@runCatching null
        val rewritten = if (own) body + ("category" to JsonPrimitive(actualCategoryId)) else body
        JsonObject(if (moved == null) rewritten else rewritten + ("subtransactions" to JsonArray(moved))).toString()
    }.getOrNull()

private fun JsonElement.withCategory(
    from: String,
    to: String,
): JsonElement {
    val line = this as? JsonObject ?: return this
    return if ((line["category"] as? JsonPrimitive)?.contentOrNull == from) JsonObject(line + ("category" to JsonPrimitive(to))) else this
}

private fun LocalBudgetRepository.rewritePayeeReference(
    bodyJson: String,
    temporaryPayeeId: String,
    actualPayeeId: String,
): String? =
    runCatching {
        val body = Json.parseToJsonElement(bodyJson).jsonObject
        if (body["payee"]?.let { (it as? JsonPrimitive)?.contentOrNull } != temporaryPayeeId) {
            return@runCatching null
        }
        JsonObject(body + ("payee" to JsonPrimitive(actualPayeeId))).toString()
    }.getOrNull()

private fun LocalBudgetRepository.rewriteReference(
    bodyJson: String,
    field: String,
    temporaryId: String,
    actualId: String,
): String? =
    runCatching {
        val body = Json.parseToJsonElement(bodyJson).jsonObject
        if ((body[field] as? JsonPrimitive)?.contentOrNull != temporaryId) return@runCatching null
        JsonObject(body + (field to JsonPrimitive(actualId))).toString()
    }.getOrNull()

internal const val UNREADABLE_SCHEDULE_ACTION = "invalid-queued-action"

private sealed interface SchedulePayeeRewrite {
    data object Unchanged : SchedulePayeeRewrite

    data object Unreadable : SchedulePayeeRewrite

    class Changed(
        val patch: String,
    ) : SchedulePayeeRewrite
}

private fun rewriteSchedulePayee(
    payloadJson: String,
    temporaryPayeeId: String,
    actualPayeeId: String,
): SchedulePayeeRewrite {
    val payload =
        try {
            Json.parseToJsonElement(payloadJson) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return SchedulePayeeRewrite.Unreadable
    val fields = payload["fields"] as? JsonObject ?: return SchedulePayeeRewrite.Unchanged
    if ((fields["payeeId"] as? JsonPrimitive)?.contentOrNull != temporaryPayeeId) return SchedulePayeeRewrite.Unchanged
    return SchedulePayeeRewrite.Changed(
        JsonObject(payload + ("fields" to JsonObject(fields + ("payeeId" to JsonPrimitive(actualPayeeId))))).toString(),
    )
}
