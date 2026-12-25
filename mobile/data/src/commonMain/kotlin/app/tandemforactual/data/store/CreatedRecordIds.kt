package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity

internal enum class CreatedRecordKind(
    val actions: Set<String>,
) {
    PAYEE(setOf("CREATE_PAYEE")),
    CATEGORY(setOf("CREATE_CATEGORY", "REFRESH_CATEGORY_CREATE")),
    ACCOUNT(setOf("CREATE_ACCOUNT")),
}

internal suspend fun LocalBudgetRepository.rememberCreatedId(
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
                    CreatedRecordKind.CATEGORY -> operation.copy(optimisticCategoryId = actualId)
                    CreatedRecordKind.ACCOUNT -> operation.copy(optimisticAccountId = actualId)
                },
            )
        }
}

private fun OutboxOperationEntity.createdId(): String? = optimisticPayeeId ?: optimisticCategoryId ?: optimisticAccountId

/**
 * The ids Actual gave payees, categories and accounts made on this device, by the temporary id they had. A form opened
 * before the create finished still holds the temporary id, so anything saved with it is pointed at the real record.
 */
suspend fun LocalBudgetRepository.createdRecordIds(): Map<String, String> {
    val all = CreatedRecordKind.entries.flatMap { it.actions }.toSet()
    return database
        .outboxDao()
        .findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        .filter { it.action in all }
        .mapNotNull { operation -> operation.createdId()?.let { operation.recordId to it } }
        .toMap()
}

suspend fun LocalBudgetRepository.withCreatedIds(text: String): String =
    if (text.contains(LOCAL_ID_PREFIX)) createdRecordIds().replaceIn(text) else text

private fun Map<String, String>.replaceIn(text: String): String =
    entries.fold(text) { current, (localId, actualId) -> current.replace(localId, actualId) }

internal suspend fun LocalBudgetRepository.withCreatedIds(request: LocalWriteRequest): LocalWriteRequest {
    val created = createdRecordIds()
    if (created.isEmpty()) return request
    val projection = request.optimisticProjection
    return request.copy(
        patchJson = created.replaceIn(request.patchJson),
        optimisticJson = request.optimisticJson?.let(created::replaceIn),
        optimisticProjection =
            projection?.copy(
                accountId = projection.accountId?.let { created[it] ?: it },
                categoryId = projection.categoryId?.let { created[it] ?: it },
                payeeId = projection.payeeId?.let { created[it] ?: it },
            ),
    )
}

private const val LOCAL_ID_PREFIX = "local-"
