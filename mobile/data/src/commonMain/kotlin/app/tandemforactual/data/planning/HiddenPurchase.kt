package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive

/** A purchase the Year in review doesn't name; it still counts in every total. */
object HiddenPurchase {
    const val TYPE = "planning.hidden_purchase"
    private const val ID_PREFIX = "hidden_purchase:"
    internal const val TRANSACTION = "transactionId"

    fun recordId(transactionId: String): String = ID_PREFIX + transactionId
}

/** The ids of the hidden purchases' transactions. */
fun PlanningStore.hiddenPurchases(): Flow<Set<String>> =
    observe(HiddenPurchase.TYPE).map { list ->
        list.mapNotNullTo(mutableSetOf()) { (_, body) -> body.text(HiddenPurchase.TRANSACTION) }
    }

suspend fun PlanningStore.hidePurchase(transactionId: String) {
    val body = jsonOf(HiddenPurchase.TRANSACTION to JsonPrimitive(transactionId))
    put(HiddenPurchase.recordId(transactionId), HiddenPurchase.TYPE, body)
}

suspend fun PlanningStore.showPurchases(transactionIds: Collection<String>) {
    transactionIds.forEach { delete(HiddenPurchase.recordId(it), HiddenPurchase.TYPE) }
}
