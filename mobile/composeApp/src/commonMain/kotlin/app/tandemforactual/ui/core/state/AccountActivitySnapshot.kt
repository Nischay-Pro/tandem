package app.tandemforactual.ui.core.state

internal data class AccountActivitySnapshot(
    val transactions: List<TransactionItem>,
    val offset: Int,
    val hasMore: Boolean,
)
