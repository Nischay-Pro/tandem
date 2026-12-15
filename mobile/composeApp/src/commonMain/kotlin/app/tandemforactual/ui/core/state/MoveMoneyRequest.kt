package app.tandemforactual.ui.core.state

/**
 * A move asked for from outside the category screen: [coverMinor] above zero covers that much overspending, and a
 * shortcut can name the categories and amount.
 */
internal data class MoveMoneyRequest(
    val coverMinor: Long,
    val fromId: String? = null,
    val toId: String? = null,
    val amountMinor: Long? = null,
)

/** What a move of [requestedMinor] out of To budget moves: no more than To budget has, and nothing when it has none. */
internal fun toBudgetCap(
    requestedMinor: Long,
    toBudgetMinor: Long?,
): Long = requestedMinor.coerceAtMost(toBudgetMinor ?: 0L).coerceAtLeast(0L)
