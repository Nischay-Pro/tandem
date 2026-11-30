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
