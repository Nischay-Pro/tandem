package app.tandemforactual.ui.feature.transactions.receipt

/** What Tandem read from an order confirmation or e-receipt shared into the app. */
internal data class SharedOrder(
    val merchant: String?,
    val date: String?,
    val totalMinor: Long?,
    val currency: String?,
    val lines: List<String>,
) {
    val items: List<ReceiptLineItem> get() = parseReceiptItems(lines)
}
