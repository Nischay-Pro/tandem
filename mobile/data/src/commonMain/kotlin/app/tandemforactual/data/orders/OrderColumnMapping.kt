package app.tandemforactual.data.orders

import kotlin.math.abs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** What a column of another retailer's order export holds. */
enum class OrderField(
    internal val headers: List<String>,
) {
    ORDER_ID(listOf("orderid", "ordernumber", "orderno", "invoicenumber", "receiptnumber", "transactionid", "order")),
    DATE(listOf("orderdate", "date", "purchasedate", "transactiondate", "orderplaced", "dateordered")),
    ITEM(listOf("productname", "itemname", "item", "itemdescription", "description", "product", "title", "name")),
    PRICE(listOf("itemtotal", "linetotal", "itemsubtotal", "unitprice", "itemprice", "price", "amount")),
    QUANTITY(listOf("quantity", "qty")),
    TOTAL(listOf("ordertotal", "grandtotal", "totalcharged", "amountcharged", "chargedamount", "total")),
    CHARGE_DATE(listOf("shipdate", "shippeddate", "shipmentdate", "chargedate")),
    PAYMENT(listOf("paymentmethod", "paymentinstrumenttype", "paymenttype", "payment", "card")),
}

/**
 * How to read one retailer's order export: which header holds each [OrderField], and whether its dates put the day first.
 * Kept per retailer, so the next export from the same shop reads the same way.
 */
data class OrderColumnMapping(
    val retailer: String,
    val columns: Map<OrderField, String>,
    val dayFirst: Boolean,
) {
    /** A name to match payees by, a date, and a price or total to match amounts by. */
    val ready: Boolean
        get() = retailer.isNotBlank() && OrderField.DATE in columns && (OrderField.PRICE in columns || OrderField.TOTAL in columns)

    /** True when every column this mapping reads is in [header]. */
    fun fits(header: List<String>): Boolean {
        val keys = header.map(::orderHeaderKey).toSet()
        return columns.isNotEmpty() && columns.values.all { orderHeaderKey(it) in keys }
    }

    fun toJson(): JsonObject =
        JsonObject(
            mapOf(
                "retailer" to JsonPrimitive(retailer),
                "columns" to JsonObject(columns.entries.associate { (field, header) -> field.name to JsonPrimitive(header) }),
                "dayFirst" to JsonPrimitive(dayFirst),
            ),
        )

    companion object {
        const val TYPE = "planning.retail_order_mapping"

        fun fromJson(body: JsonObject): OrderColumnMapping? {
            val retailer = (body["retailer"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) ?: return null
            val columns =
                (body["columns"] as? JsonObject)
                    .orEmpty()
                    .mapNotNull { (name, header) ->
                        val field = OrderField.entries.firstOrNull { it.name == name }
                        val text = (header as? JsonPrimitive)?.contentOrNull
                        if (field == null || text == null) null else field to text
                    }.toMap()
            return OrderColumnMapping(retailer, columns, (body["dayFirst"] as? JsonPrimitive)?.booleanOrNull == true)
        }
    }
}

/** A first guess at a mapping from the header's names. Each column is used for one field at most. */
fun guessOrderMapping(
    header: List<String>,
    retailer: String,
): OrderColumnMapping {
    val keyed = header.associateBy(::orderHeaderKey)
    val used = mutableSetOf<String>()
    val columns = mutableMapOf<OrderField, String>()
    for (field in OrderField.entries) {
        val key = field.headers.firstOrNull { it in keyed && it !in used } ?: continue
        used += key
        columns[field] = keyed.getValue(key)
    }
    val price = columns[OrderField.PRICE]?.let(::orderHeaderKey)
    if (price != null && price !in UNIT_PRICES) columns.remove(OrderField.QUANTITY)
    return OrderColumnMapping(retailer, columns, dayFirst = false)
}

private val UNIT_PRICES = setOf("unitprice", "itemprice", "price")

private class MappedRow(
    val group: String,
    val orderId: String?,
    val date: String,
    val chargeDate: String,
    val itemAmount: Long?,
    val total: Long?,
    val name: String,
    val payment: String,
) {
    val refund: Boolean get() = (itemAmount ?: total ?: 0L) < 0
}

/**
 * Orders from an export read with [mapping]: rows grouped by order id, or by date and total without one, and within an
 * order by charge date. Negative amounts are refunds. Rows without a readable date or amount are skipped.
 */
fun parseMappedOrders(
    rows: List<List<String>>,
    mapping: OrderColumnMapping,
): OrderImport {
    val columns = OrderColumns(rows.first())

    fun cell(
        row: List<String>,
        field: OrderField,
    ): String = mapping.columns[field]?.let { columns.cell(row, orderHeaderKey(it)) }.orEmpty()

    var skipped = 0
    val parsed =
        rows.drop(1).mapNotNull { row ->
            val date = parseOrderDate(cell(row, OrderField.DATE), mapping.dayFirst)
            val quantity = cell(row, OrderField.QUANTITY).toIntOrNull()?.takeIf { it > 0 } ?: 1
            val price = parseOrderAmount(cell(row, OrderField.PRICE))?.let { it * quantity }
            val total = parseOrderAmount(cell(row, OrderField.TOTAL))
            if (date == null || (price == null && total == null)) {
                skipped++
                return@mapNotNull null
            }
            val orderId = cell(row, OrderField.ORDER_ID).takeIf(String::isNotBlank)
            val name = cell(row, OrderField.ITEM).take(MAX_ITEM_NAME).ifBlank { mapping.retailer }
            MappedRow(
                group = orderId ?: "$date|${cell(row, OrderField.TOTAL)}",
                orderId = orderId,
                date = date,
                chargeDate = parseOrderDate(cell(row, OrderField.CHARGE_DATE), mapping.dayFirst) ?: date,
                itemAmount = price,
                total = total,
                name = if (quantity > 1) "$quantity × $name" else name,
                payment = cell(row, OrderField.PAYMENT),
            )
        }
    val orders = parsed.groupBy { it.group }.values.mapNotNull { lines -> mappedOrder(mapping.retailer, lines) }
    return OrderImport(orders, skipped)
}

private fun mappedOrder(
    retailer: String,
    lines: List<MappedRow>,
): RetailOrder? {
    val groups =
        lines.partition { it.refund }.toList().flatMap { side ->
            val byDate = side.groupBy { it.chargeDate }.entries.toList()
            val magnitudes = chargeMagnitudes(byDate.map { it.value })
            byDate.zip(magnitudes).mapNotNull { (entry, magnitude) ->
                val items = entry.value.mapNotNull { row -> row.itemAmount?.takeIf { it != 0L }?.let { RetailItem(row.name, abs(it)) } }
                val refund = entry.value.first().refund
                if (magnitude == 0L) null else Triple(entry.key, if (refund) magnitude else -magnitude, items)
            }
        }
    if (groups.isEmpty()) return null
    val date = lines.minOf { it.date }
    val id = lines.first().orderId ?: "$date-${abs(groups.sumOf { it.second })}"
    val payment = lines.map { it.payment }.distinct().joinToString(" ")
    return RetailOrder(id, retailer, date, orderCharges(id, groups), cardDigitsIn(payment), splitPaymentIn(payment), emptySet())
}

/**
 * Each charge's size: its own total when every charge has a different one, the order's total shared by item value when the
 * total repeats on every row, or else the sum of its items.
 */
private fun chargeMagnitudes(charges: List<List<MappedRow>>): List<Long> {
    val itemSums = charges.map { rows -> rows.sumOf { abs(it.itemAmount ?: 0L) } }
    val totals = charges.map { rows -> rows.firstNotNullOfOrNull { it.total }?.let { abs(it) } }
    val orderTotal = totals.firstNotNullOfOrNull { it }
    return when {
        null !in totals && totals.distinct().size == charges.size -> totals.filterNotNull()
        orderTotal != null -> spreadProportionally(itemSums, orderTotal)
        else -> itemSums
    }
}
