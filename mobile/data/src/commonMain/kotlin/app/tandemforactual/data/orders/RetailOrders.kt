package app.tandemforactual.data.orders

import app.tandemforactual.data.planning.PlanningStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How an import went: orders new to this budget, orders with new charges, orders already here, and orders too old. */
data class OrderImportResult(
    val added: Int,
    val updated: Int,
    val unchanged: Int,
    val tooOld: Int,
)

/**
 * Imported orders, the column mapping for each retailer and the categories items were given, kept as sealed planning
 * records: on this device, in Tandem's backups and extension sync, and never in Actual.
 */
class RetailOrders(
    private val store: PlanningStore,
) {
    fun orders(): Flow<List<RetailOrder>> =
        store.observe(RetailOrder.TYPE).map { list -> list.mapNotNull { RetailOrder.fromJson(it.second) }.sortedBy { it.recordId } }

    fun mappings(): Flow<List<OrderColumnMapping>> =
        store.observe(OrderColumnMapping.TYPE).map { list -> list.mapNotNull { OrderColumnMapping.fromJson(it.second) } }

    /** The category chosen before for each item, by retailer key and then [orderItemKey]. */
    fun itemCategories(): Flow<Map<String, Map<String, String>>> =
        store.observe(ITEM_CATEGORIES_TYPE).map { list -> list.associate { (id, body) -> id to learnedIn(body) } }

    /**
     * Adds [incoming] orders dated on or after [since], merging each into the order already kept under its id, so importing the
     * same file twice changes nothing and a later export adds only what is new.
     */
    suspend fun import(
        incoming: List<RetailOrder>,
        since: String,
    ): OrderImportResult {
        val kept = orders().first().associateByTo(mutableMapOf()) { it.recordId }
        var added = 0
        var updated = 0
        var unchanged = 0
        val recent = incoming.filter { it.date >= since }
        for (order in recent) {
            val current = kept[order.recordId]
            val next = current?.mergedWith(order) ?: order.copy(charges = order.charges.sortedWith(chargeOrder))
            when {
                current == null -> added++
                next == current -> unchanged++
                else -> updated++
            }
            if (next != current) {
                store.put(next.recordId, RetailOrder.TYPE, next.toJson())
                kept[next.recordId] = next
            }
        }
        return OrderImportResult(added, updated, unchanged, incoming.size - recent.size)
    }

    /** Sets a charge aside so it no longer waits for a match, or brings it back. */
    suspend fun setDismissed(
        order: RetailOrder,
        key: String,
        dismissed: Boolean,
    ) {
        val current = orders().first().firstOrNull { it.recordId == order.recordId } ?: return
        val keys = if (dismissed) current.dismissed + key else current.dismissed - key
        store.put(current.recordId, RetailOrder.TYPE, current.copy(dismissed = keys).toJson())
    }

    suspend fun delete(finished: List<RetailOrder>) {
        finished.forEach { store.delete(it.recordId, RetailOrder.TYPE) }
    }

    suspend fun save(mapping: OrderColumnMapping) {
        store.put(retailerKey(mapping.retailer), OrderColumnMapping.TYPE, mapping.toJson())
    }

    /** Remembers the category given to each item, by its name, for the next order from [retailer]; the oldest are dropped. */
    suspend fun learn(
        retailer: String,
        categories: Map<String, String>,
    ) {
        if (categories.isEmpty()) return
        val id = retailerKey(retailer)
        val learned = LinkedHashMap(itemCategories().first()[id].orEmpty())
        categories.forEach { (name, category) ->
            val key = orderItemKey(name)
            learned.remove(key)
            learned[key] = category
        }
        val kept = learned.entries.toList().takeLast(MAX_LEARNED)
        store.put(id, ITEM_CATEGORIES_TYPE, JsonObject(mapOf(ITEMS to JsonObject(kept.associate { it.key to JsonPrimitive(it.value) }))))
    }
}

/** Planning record type of the categories learned for one retailer's items. */
const val ITEM_CATEGORIES_TYPE = "planning.retail_item_categories"

/** How many items' categories are remembered per retailer. */
const val MAX_LEARNED = 500

private const val ITEMS = "items"

private fun learnedIn(body: JsonObject): Map<String, String> =
    (body[ITEMS] as? JsonObject)
        .orEmpty()
        .mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }
        .toMap()
