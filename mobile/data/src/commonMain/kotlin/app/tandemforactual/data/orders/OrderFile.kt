package app.tandemforactual.data.orders

/** What an order history file turned out to be. */
sealed interface OrderFile {
    /** An export Tandem knows, read straight away. */
    data class Read(
        val import: OrderImport,
    ) : OrderFile

    /** Another retailer's CSV: its rows, and the saved or guessed mapping to read them with. */
    data class NeedsMapping(
        val rows: List<List<String>>,
        val mapping: OrderColumnMapping,
    ) : OrderFile

    /** Not a CSV with a header and at least one row. */
    data object Unreadable : OrderFile
}

/**
 * Reads an order history file: Amazon's order history or refunds straight away, anything else with the [saved] mapping
 * whose columns it has, or a guess from its header.
 */
fun readOrderFile(
    text: String,
    saved: List<OrderColumnMapping>,
): OrderFile {
    val rows = readOrderCsv(text)
    val header = rows.firstOrNull()
    if (header == null || rows.size < 2 || header.size < 2) return OrderFile.Unreadable
    return when {
        isAmazonOrderHistory(header) -> OrderFile.Read(parseAmazonOrders(rows))
        isAmazonRefunds(header) -> OrderFile.Read(parseAmazonRefunds(rows))
        else -> OrderFile.NeedsMapping(rows, saved.firstOrNull { it.fits(header) } ?: guessOrderMapping(header, ""))
    }
}
