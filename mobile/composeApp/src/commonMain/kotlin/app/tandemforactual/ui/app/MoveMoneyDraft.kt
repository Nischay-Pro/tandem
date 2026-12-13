package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.AMOUNT_LINK_PARAMETER

/** The categories and amount a move-money link names; any of them may be missing. */
internal data class MoveMoneyDraft(
    val fromId: String?,
    val toId: String?,
    val amount: String?,
) {
    /** The amount in minor units, read like a quick-add link's: a dot and no grouping. */
    fun amountMinor(fractionDigits: Int): Long? = QuickAddDraft(amount, null).amountMinor(fractionDigits)

    companion object {
        fun fromLink(link: String): MoveMoneyDraft? =
            MoveMoneyDraft(
                fromId = quickAddParameter(link, "from")?.take(MAX_ID_LENGTH),
                toId = quickAddParameter(link, "to")?.take(MAX_ID_LENGTH),
                amount = quickAddParameter(link, AMOUNT_LINK_PARAMETER),
            ).takeIf { it.fromId != null || it.toId != null || it.amount != null }
    }
}

private const val MAX_ID_LENGTH = 100
