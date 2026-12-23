package app.tandemforactual.ui.core.state

internal data class AccountActivitySnapshot(
    val transactions: List<TransactionItem>,
    val offset: Int,
    val hasMore: Boolean,
    /** The same page as Reconcile ticks it, with each split once instead of its parts. */
    val reconcilable: List<TransactionItem> = emptyList(),
)
