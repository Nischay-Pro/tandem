package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity

enum class CreatedRecordKind(
    val actions: Set<String>,
) {
    PAYEE(setOf("CREATE_PAYEE")),
    CATEGORY(setOf("CREATE_CATEGORY", "REFRESH_CATEGORY_CREATE")),
    ACCOUNT(setOf("CREATE_ACCOUNT")),
    GROUP(setOf("CREATE_CATEGORY_GROUP", "REFRESH_CATEGORY_GROUP_CREATE")),
}

/** The real id is kept on the finished create's own queue entry, in the field its kind of record would use. */
suspend fun LocalBudgetRepository.rememberCreatedId(
    budgetId: String,
    kind: CreatedRecordKind,
    localId: String,
    actualId: String,
) {
    val outbox = database.outboxDao()
    outbox
        .findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        .filter { it.budgetId == budgetId && it.recordId == localId && it.action in kind.actions }
        .forEach { operation ->
            outbox.put(
                when (kind) {
                    CreatedRecordKind.PAYEE -> operation.copy(optimisticPayeeId = actualId)
                    CreatedRecordKind.CATEGORY, CreatedRecordKind.GROUP -> operation.copy(optimisticCategoryId = actualId)
                    CreatedRecordKind.ACCOUNT -> operation.copy(optimisticAccountId = actualId)
                },
            )
        }
}

/**
 * The ids Actual gave payees, categories, category groups and accounts made on this device, by the temporary id they had.
 * A form opened before the create finished still holds the temporary id, so anything saved with it is pointed at the real record.
 */
suspend fun LocalBudgetRepository.createdRecordIds(): Map<String, String> {
    createdIdReads += 1
    return database.outboxDao().findCreatedRecordIds().associate { it.recordId to it.createdId }
}

suspend fun LocalBudgetRepository.withCreatedIds(text: String): String =
    if (text.contains(LOCAL_ID_PREFIX)) createdRecordIds().replaceIn(text) else text

/** The created ids a form holding [ids] may need: read only when one of them is a temporary id. */
suspend fun LocalBudgetRepository.createdIdsAmong(ids: List<String?>): Map<String, String> =
    if (ids.any { it?.startsWith(LOCAL_ID_PREFIX) == true }) createdRecordIds() else emptyMap()

/** The created ids [requests] may need, read once for all of them and not at all when none holds a temporary id. */
internal suspend fun LocalBudgetRepository.createdIdsFor(requests: List<LocalWriteRequest>): Map<String, String> =
    if (requests.any { it.usesTemporaryId() }) createdRecordIds() else emptyMap()

private fun LocalWriteRequest.usesTemporaryId(): Boolean =
    patchJson.contains(LOCAL_ID_PREFIX) ||
        optimisticJson?.contains(LOCAL_ID_PREFIX) == true ||
        listOf(optimisticProjection?.accountId, optimisticProjection?.categoryId, optimisticProjection?.payeeId).any {
            it?.startsWith(LOCAL_ID_PREFIX) == true
        }

/** Points a write that went back in the queue at the real ids of what was created while it was out. */
internal suspend fun LocalBudgetRepository.remapFinishedCreates(operation: OutboxOperationEntity) {
    val text = operation.patchJson + operation.optimisticJson.orEmpty()
    if (!text.contains(LOCAL_ID_PREFIX)) return
    database
        .outboxDao()
        .findCreatedRecordIds()
        .filter { text.contains(it.recordId) }
        .forEach { row ->
            when (CreatedRecordKind.entries.first { row.action in it.actions }) {
                CreatedRecordKind.PAYEE -> remapPendingPayeeReferences(operation.budgetId, row.recordId, row.createdId)
                CreatedRecordKind.CATEGORY -> remapPendingCategoryReferences(operation.budgetId, row.recordId, row.createdId)
                CreatedRecordKind.ACCOUNT -> remapPendingAccountReferences(operation.budgetId, row.recordId, row.createdId)
                CreatedRecordKind.GROUP -> Unit
            }
        }
}

private fun Map<String, String>.replaceIn(text: String): String =
    entries.fold(text) { current, (localId, actualId) -> current.replace(localId, actualId) }

internal fun LocalWriteRequest.withCreatedIds(created: Map<String, String>): LocalWriteRequest {
    if (created.isEmpty()) return this
    val projection = optimisticProjection
    return copy(
        patchJson = created.replaceIn(patchJson),
        optimisticJson = optimisticJson?.let(created::replaceIn),
        optimisticProjection =
            projection?.copy(
                accountId = projection.accountId?.let { created[it] ?: it },
                categoryId = projection.categoryId?.let { created[it] ?: it },
                payeeId = projection.payeeId?.let { created[it] ?: it },
            ),
    )
}

private const val LOCAL_ID_PREFIX = "local-"
