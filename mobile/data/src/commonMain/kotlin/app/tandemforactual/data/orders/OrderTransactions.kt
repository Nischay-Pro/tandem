package app.tandemforactual.data.orders

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

/**
 * The transactions orders can match, from the device's records: live, not transfers and not split lines. Each carries
 * its payee's name with the payee the bank sent, and its account's name, for matching the retailer and card digits.
 */
fun orderTransactions(
    records: List<BudgetRecordEntity>,
    payees: List<BudgetRecordEntity>,
    accounts: List<BudgetRecordEntity>,
): List<OrderTransaction> {
    val payeeNames = recordNames(payees)
    val accountNames = recordNames(accounts)
    return records.mapNotNull { record ->
        record.body()?.takeIf { record.matchable(it) }?.let { body -> orderTransaction(record, body, payeeNames, accountNames) }
    }
}

/** Whether a record is a live transaction an order can match: not deleted, not a transfer and not a split line. */
private fun BudgetRecordEntity.matchable(body: JsonObject): Boolean {
    val deleted = localDeleted || remoteDeleted
    return !deleted && transfer != true && !body.flag("isChild")
}

private fun orderTransaction(
    record: BudgetRecordEntity,
    body: JsonObject,
    payeeNames: Map<String, String>,
    accountNames: Map<String, String>,
): OrderTransaction? {
    val date = record.recordDate ?: return null
    val amount = record.amountMinor ?: return null
    return OrderTransaction(
        id = record.recordId,
        date = date,
        amountMinor = amount,
        payee = listOfNotNull(record.payeeId?.let { payeeNames[it] }, body.stringValue("importedPayee")).joinToString(" "),
        account = record.accountId?.let { accountNames[it] }.orEmpty(),
        notes = body.stringValue("notes") ?: record.notes.orEmpty(),
        payeeId = record.payeeId,
        categoryId = record.categoryId,
        split = record.isParent || body.flag("isParent") || (body["subtransactions"] as? JsonArray).orEmpty().isNotEmpty(),
    )
}

private fun recordNames(records: List<BudgetRecordEntity>): Map<String, String> =
    records.associate { record -> record.recordId to (record.displayName ?: record.body()?.stringValue("name")).orEmpty() }

private fun BudgetRecordEntity.body(): JsonObject? =
    (localJson ?: remoteJson)?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

private fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true
