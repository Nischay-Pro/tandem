package app.tandemforactual.data.orders

import app.tandemforactual.data.actual.JS_SPACE
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** One line of an order: what was bought and what it cost in hundredths. */
data class RetailItem(
    val name: String,
    val amountMinor: Long,
)

/**
 * One payment of an order: a shipment's charge, or a refund. [amountMinor] has the sign the bank shows, negative for a
 * charge and positive for a refund. [key] is what the transaction's notes carry once it is applied.
 */
data class RetailCharge(
    val key: String,
    val date: String,
    val amountMinor: Long,
    val items: List<RetailItem>,
) {
    val refund: Boolean get() = amountMinor > 0
}

/**
 * An order read from a retailer's order history. [cardDigits] are the last digits of the card it was paid with, when the
 * export says; [splitPayment] marks an order paid partly by gift card or another card, so its charges won't add up.
 * [dismissed] holds the keys of charges the person chose to leave unmatched.
 */
data class RetailOrder(
    val id: String,
    val retailer: String,
    val date: String,
    val charges: List<RetailCharge>,
    val cardDigits: String?,
    val splitPayment: Boolean,
    val dismissed: Set<String>,
) {
    /** The planning record this order is kept in: one per retailer and order id. */
    val recordId: String get() = "${retailerKey(retailer)}:$id"

    fun toJson(): JsonObject =
        JsonObject(
            listOfNotNull(
                "id" to JsonPrimitive(id),
                "retailer" to JsonPrimitive(retailer),
                "date" to JsonPrimitive(date),
                "charges" to JsonArray(charges.map { it.toJson() }),
                cardDigits?.let { "cardDigits" to JsonPrimitive(it) },
                "splitPayment" to JsonPrimitive(splitPayment),
                "dismissed" to JsonArray(dismissed.sorted().map(::JsonPrimitive)),
            ).toMap(),
        )

    /**
     * This order with [incoming]'s charges in place of the ones of the same kind: an order history replaces shipments, a
     * returns file replaces refunds. What the person dismissed stays dismissed.
     */
    fun mergedWith(incoming: RetailOrder): RetailOrder {
        val kinds = incoming.charges.map { it.refund }.toSet()
        val charges = (this.charges.filterNot { it.refund in kinds } + incoming.charges).sortedWith(chargeOrder)
        val purchases = incoming.charges.any { !it.refund }
        return copy(
            date = if (purchases) incoming.date else date,
            charges = charges,
            cardDigits = incoming.cardDigits ?: cardDigits,
            splitPayment = splitPayment || incoming.splitPayment,
        )
    }

    companion object {
        const val TYPE = "planning.retail_order"

        fun fromJson(body: JsonObject): RetailOrder? {
            val id = body.text("id") ?: return null
            val retailer = body.text("retailer") ?: return null
            val date = body.text("date") ?: return null
            val charges = (body["charges"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::chargeFromJson) }
            return RetailOrder(
                id,
                retailer,
                date,
                charges,
                body.text("cardDigits"),
                (body["splitPayment"] as? JsonPrimitive)?.booleanOrNull == true,
                (body["dismissed"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet(),
            )
        }
    }
}

internal val chargeOrder: Comparator<RetailCharge> = compareBy({ it.refund }, { it.date }, { it.key })

/** A retailer's name reduced to lowercase letters and digits, for record ids and matching payees. */
fun retailerKey(retailer: String): String = retailer.lowercase().filter(Char::isLetterOrDigit)

private fun RetailCharge.toJson(): JsonObject =
    JsonObject(
        mapOf(
            "key" to JsonPrimitive(key),
            "date" to JsonPrimitive(date),
            "amount" to JsonPrimitive(amountMinor),
            "items" to JsonArray(items.map { JsonArray(listOf(JsonPrimitive(it.name), JsonPrimitive(it.amountMinor))) }),
        ),
    )

private fun chargeFromJson(body: JsonObject): RetailCharge? {
    val key = body.text("key") ?: return null
    val date = body.text("date") ?: return null
    val amount = (body["amount"] as? JsonPrimitive)?.longOrNull ?: return null
    val items =
        (body["items"] as? JsonArray).orEmpty().mapNotNull { element ->
            val pair = element as? JsonArray
            val name = (pair?.getOrNull(0) as? JsonPrimitive)?.takeIf { it.isString }?.content
            val price = (pair?.getOrNull(1) as? JsonPrimitive)?.longOrNull
            if (name == null || price == null) null else RetailItem(name, price)
        }
    return RetailCharge(key, date, amount, items)
}

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

/**
 * Charges for one order's rows, each a group of items paid together, keyed so the same export always gives the same keys:
 * the order id for a single charge, then `/2`, `/3` for later shipments and `/r`, `/r2` for refunds.
 */
fun orderCharges(
    orderId: String,
    groups: List<Triple<String, Long, List<RetailItem>>>,
): List<RetailCharge> {
    val sorted = groups.sortedWith(compareBy({ it.second > 0 }, { it.first }, { it.second }))
    val purchases = sorted.filter { it.second <= 0 }
    val refunds = sorted.filter { it.second > 0 }
    val base = orderTagId(orderId)
    return purchases.mapIndexed { index, (date, amount, items) ->
        RetailCharge(if (index == 0) base else "$base/${index + 1}", date, amount, items)
    } +
        refunds.mapIndexed { index, (date, amount, items) ->
            RetailCharge(if (index == 0) "$base/r" else "$base/r${index + 1}", date, amount, items)
        }
}

/** An order id as it can sit in notes: no spaces, and no `#` that Actual would read as a tag. */
fun orderTagId(orderId: String): String = orderId.trim().replace(Regex("[#$JS_SPACE]+"), "-")
