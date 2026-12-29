package app.tandemforactual.data.counting

import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.IsoText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads transactions one JSON record at a time, keeping only what counting needs. A transfer's other account is found
 * from the payee, else from the transferred row's own account, which may arrive later, so [finish] settles those.
 */
internal class JsonTransactionReader(
    payees: List<JsonObject>,
) {
    private val payees = payees.mapNotNull { payee -> payee.text("id")?.let { it to payee } }.toMap()
    private val accountOf = HashMap<String, String>()
    private val counted = ArrayList<CountedTransaction>()
    private val transferred = ArrayList<Pair<Int, String>>()

    fun add(json: JsonObject) {
        json.text("id")?.let { id -> json.text("account")?.let { accountOf[id] = it } }
        val tx = read(json) ?: return
        if (tx.transferAccountId == null) json.text(TRANSFER_ID_KEYS)?.let { transferred += counted.size to it }
        counted += tx
    }

    fun finish(): List<CountedTransaction> {
        transferred.forEach { (index, transferId) -> counted[index] = counted[index].copy(transferAccountId = accountOf[transferId]) }
        transferred.clear()
        return counted
    }

    private fun read(json: JsonObject): CountedTransaction? {
        val id = json.text("id") ?: return null
        val date = json.text("date")?.takeIf { it.length >= IsoText.DATE_LENGTH } ?: return null
        val amount = (json["amount"] as? JsonPrimitive)?.longOrNull ?: return null
        val payee = json.text("payee")?.let(payees::get)
        return CountedTransaction(
            id = id,
            accountId = json.text("account"),
            date = IsoText.date(date),
            amountMinor = amount,
            categoryId = json.text("category"),
            transferAccountId = payee?.text(TRANSFER_ACCOUNT_KEYS),
            isParent = json.truthy(PARENT_KEYS),
            startingBalance = json.truthy(STARTING_BALANCE_KEYS) || payee.isStartingBalance(),
            payeeId = json.text("payee"),
            parentId = json.text("parentId") ?: json.text("parent_id"),
        )
    }
}
