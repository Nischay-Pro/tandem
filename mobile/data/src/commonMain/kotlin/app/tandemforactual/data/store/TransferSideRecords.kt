package app.tandemforactual.data.store

import app.tandemforactual.data.actual.TRANSACTION_SORT_ORDER_FIELD
import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.withNotes
import app.tandemforactual.data.queued.isOffBudget
import app.tandemforactual.data.queued.parseObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

private const val ACCOUNT_RECORD_TYPE = "account"

internal suspend fun overlayRealSide(
    dao: BudgetRecordDao,
    own: BudgetRecordEntity,
    found: Pair<BudgetRecordEntity, JsonObject>,
    target: String,
) {
    val (partner, synced) = found
    val sameSide = isOffBudget(dao, own.budgetId, own.accountId) == isOffBudget(dao, own.budgetId, target)
    val changes =
        mutableMapOf<String, JsonElement>(
            "account" to JsonPrimitive(target),
            "payee" to JsonPrimitive(dao.findTransferPayeeId(own.budgetId, own.accountId.orEmpty())),
            "notes" to JsonPrimitive(own.notes),
            "amount" to JsonPrimitive(own.amountMinor?.let { -it }),
        )
    if (sameSide) changes["category"] = JsonNull
    val json = JsonObject(synced + changes).toString()
    dao.put(partner.showing(json))
}

internal suspend fun showNewSide(
    dao: BudgetRecordDao,
    own: BudgetRecordEntity,
    target: String,
) {
    val amount = own.amountMinor ?: return
    val date = own.recordDate ?: return
    val json =
        buildJsonObject {
            put("id", transferSideId(own.recordId))
            put("account", target)
            put("amount", -amount)
            dao.findTransferPayeeId(own.budgetId, own.accountId.orEmpty())?.let { put("payee", it) }
            put("date", date)
            put("transferId", own.recordId)
            own.notes?.let { put("notes", it) }
            put("cleared", false)
            put("reconciled", false)
            put("isParent", false)
            put("isChild", false)
            put(TRANSACTION_SORT_ORDER_FIELD, own.sortOrder)
        }.toString()
    val current = dao.find(own.budgetId, TRANSACTION_RECORD_TYPE, transferSideId(own.recordId))
    dao.put((current ?: emptyOverlay(own.budgetId, transferSideId(own.recordId))).showing(json))
}

private suspend fun isOffBudget(
    dao: BudgetRecordDao,
    budgetId: String,
    accountId: String?,
): Boolean =
    accountId?.let { dao.find(budgetId, ACCOUNT_RECORD_TYPE, it) }?.let { parseObject(it.localJson ?: it.remoteJson)?.isOffBudget() } ==
        true

private fun emptyOverlay(
    budgetId: String,
    id: String,
): BudgetRecordEntity =
    BudgetRecordEntity(
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD_TYPE,
        recordId = id,
        remoteJson = null,
        remoteRevision = null,
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
    )

private fun BudgetRecordEntity.showing(json: String): BudgetRecordEntity {
    val projection = Json.parseToJsonElement(json).jsonObject.toProjection()
    val metadata = parseDisplayMetadata(json)
    val search = parseTransactionSearchMetadata(json)
    return copy(
        localJson = json,
        localDeleted = false,
        recordDate = projection.recordDate,
        accountId = projection.accountId,
        categoryId = projection.categoryId,
        payeeId = projection.payeeId,
        amountMinor = projection.amountMinor,
        budgetMonth = projection.budgetMonth,
        displayName = metadata?.displayName,
        cleared = search?.cleared,
        reconciled = search?.reconciled,
        approved = search?.approved,
        matched = search?.matched,
        transfer = search?.transfer,
        isParent = false,
        sortOrder = search?.sortOrder ?: sortOrder,
    ).withNotes(metadata?.notes)
}
