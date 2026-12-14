package app.tandemforactual.data.orders

private val isoDate = Regex("""\d{4}-\d{2}-\d{2}""")

/**
 * Reads bytes as an order history file the way the import does, naming the shop when the guessed mapping has no name,
 * and checks every date it reads and every order's saved form.
 */
object OrderFileFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        if (data.isEmpty()) return
        val dayFirst = data[0].toInt() and 1 == 1
        val text = data.copyOfRange(1, data.size).decodeToString()
        val orders =
            when (val file = readOrderFile(text, emptyList())) {
                is OrderFile.Read -> file.import.orders
                is OrderFile.NeedsMapping -> mappedOrders(file, dayFirst)
                OrderFile.Unreadable -> emptyList()
            }
        orders.forEach { order ->
            checkDate(order.date)
            order.charges.forEach { checkDate(it.date) }
            check(RetailOrder.fromJson(order.toJson()) == order) { "Order ${order.id} changed when saved and read again" }
        }
        readOrderCsv(text).forEach { row ->
            row.forEach { cell ->
                parseOrderAmount(cell)
                parseOrderDate(cell, dayFirst)?.let(::checkDate)
            }
        }
    }
}

private fun mappedOrders(
    file: OrderFile.NeedsMapping,
    dayFirst: Boolean,
): List<RetailOrder> {
    val mapping = file.mapping.copy(retailer = file.mapping.retailer.ifBlank { "Shop" }, dayFirst = dayFirst)
    return if (mapping.ready) parseMappedOrders(file.rows, mapping).orders else emptyList()
}

private fun checkDate(date: String) {
    check(isoDate.matches(date)) { "Read a date as $date" }
}
