package app.tandemforactual.data.orders

import kotlin.math.abs

/** Orders read from an export, and how many of its rows couldn't be read. */
data class OrderImport(
    val orders: List<RetailOrder>,
    val skippedRows: Int,
)

const val AMAZON = "Amazon"

private val refundAmountKeys = listOf("amountrefunded", "refundamount", "refundtotal")
private val refundDateKeys = listOf("refundcompletiondate", "refunddate", "returndate", "creationdate")
private val cardDigits = Regex("""(\d{4})(?!.*\d{4})""")
private val splitPaymentWords = Regex("""gift|\band\b|&""", RegexOption.IGNORE_CASE)

/** The last four digits of the card a payment description names, such as `Visa - 1234`. */
internal fun cardDigitsIn(payment: String): String? = cardDigits.find(payment)?.groupValues?.get(1)

/** True when a payment description names a gift card or more than one way of paying. */
internal fun splitPaymentIn(payment: String): Boolean = splitPaymentWords.containsMatchIn(payment)

/** True for the header of Amazon's `Retail.OrderHistory` file from Request your data. */
fun isAmazonOrderHistory(header: List<String>): Boolean {
    val keys = header.map(::orderHeaderKey)
    return listOf("orderid", "orderdate", "productname").all { it in keys } && ("totalowed" in keys || "unitprice" in keys)
}

/** True for the header of Amazon's refunds file, which lists each refund by order id. */
fun isAmazonRefunds(header: List<String>): Boolean {
    val keys = header.map(::orderHeaderKey)
    return "orderid" in keys && refundAmountKeys.any { it in keys } && refundDateKeys.any { it in keys }
}

/**
 * Amazon's order history: one row per item, grouped into orders and, within an order, into shipments by ship date and
 * tracking number, since Amazon charges for each shipment when it ships. Cancelled rows are left out.
 */
fun parseAmazonOrders(rows: List<List<String>>): OrderImport {
    val columns = OrderColumns(rows.first())
    var skipped = 0
    val parsed =
        rows.drop(1).mapNotNull { row ->
            val line = amazonLine(columns, row)
            if (line == null && !columns.cell(row, "orderstatus").contains("cancel", ignoreCase = true)) skipped++
            line
        }
    val orders =
        parsed.groupBy { it.orderId }.map { (orderId, lines) ->
            val first = lines.first()
            val shipments =
                lines
                    .groupBy { it.chargeDate to it.tracking }
                    .map { (key, items) -> Triple(key.first, -items.sumOf { it.amount }, items.mapNotNull { it.item }) }
                    .filter { it.second < 0 }
            RetailOrder(
                orderId,
                AMAZON,
                first.orderDate,
                orderCharges(orderId, shipments),
                lines.firstNotNullOfOrNull { it.card },
                lines.any { it.splitPayment },
                emptySet(),
            )
        }
    return OrderImport(orders.filter { it.charges.isNotEmpty() }, skipped)
}

/** Amazon's refunds: each row one refund to the card, matched like a charge with the opposite sign. */
fun parseAmazonRefunds(rows: List<List<String>>): OrderImport {
    val columns = OrderColumns(rows.first())
    val amountKey = refundAmountKeys.first { columns.has(it) }
    val dateKey = refundDateKeys.first { columns.has(it) }
    var skipped = 0
    val refunds =
        rows.drop(1).mapNotNull { row ->
            val orderId = columns.cell(row, "orderid").takeIf(String::isNotBlank)
            val date = parseOrderDate(columns.cell(row, dateKey), dayFirst = false)
            val amount = parseOrderAmount(columns.cell(row, amountKey))?.let { abs(it) }?.takeIf { it > 0 }
            if (orderId == null || date == null || amount == null) {
                skipped++
                null
            } else {
                Triple(orderId, date, amount)
            }
        }
    val orders =
        refunds.groupBy { it.first }.map { (orderId, rowsOfOrder) ->
            val charges = orderCharges(orderId, rowsOfOrder.map { Triple(it.second, it.third, emptyList()) })
            RetailOrder(orderId, AMAZON, rowsOfOrder.minOf { it.second }, charges, null, false, emptySet())
        }
    return OrderImport(orders, skipped)
}

private class AmazonLine(
    val orderId: String,
    val orderDate: String,
    val chargeDate: String,
    val tracking: String,
    val amount: Long,
    val item: RetailItem?,
    val card: String?,
    val splitPayment: Boolean,
)

private fun amazonLine(
    columns: OrderColumns,
    row: List<String>,
): AmazonLine? {
    if (columns.cell(row, "orderstatus").contains("cancel", ignoreCase = true)) return null
    val orderId = columns.cell(row, "orderid").takeIf(String::isNotBlank) ?: return null
    val orderDate = parseOrderDate(columns.cell(row, "orderdate"), dayFirst = false) ?: return null
    val quantity = columns.cell(row, "quantity").toIntOrNull()?.takeIf { it > 0 } ?: 1
    val amount =
        parseOrderAmount(columns.cell(row, "totalowed"))
            ?: parseOrderAmount(columns.cell(row, "unitprice"))?.let { it * quantity }
            ?: return null
    val name = columns.cell(row, "productname").take(MAX_ITEM_NAME).ifBlank { orderId }
    val payment = columns.cell(row, "paymentinstrumenttype")
    return AmazonLine(
        orderId = orderId,
        orderDate = orderDate,
        chargeDate = parseOrderDate(columns.cell(row, "shipdate"), dayFirst = false) ?: orderDate,
        tracking = columns.cell(row, "carriernametrackingnumber"),
        amount = amount,
        item = RetailItem(if (quantity > 1) "$quantity × $name" else name, amount).takeIf { amount > 0 },
        card = cardDigitsIn(payment),
        splitPayment = splitPaymentIn(payment),
    )
}

/** A CSV header's columns by [orderHeaderKey], for reading cells by name. */
internal class OrderColumns(
    header: List<String>,
) {
    private val indexes =
        header
            .map(::orderHeaderKey)
            .withIndex()
            .reversed()
            .associate { it.value to it.index }

    fun has(key: String): Boolean = key in indexes

    fun cell(
        row: List<String>,
        key: String,
    ): String = indexes[key]?.let { row.getOrNull(it) }.orEmpty()
}

internal const val MAX_ITEM_NAME = 120
