package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.waitingPostedBillIds
import app.tandemforactual.data.store.waitingTransferSideIds
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting
import app.tandemforactual.ui.generated.resources.session_transaction_transfer_side_waiting_unnamed

/** Why the other side of a waiting transfer can't be changed itself, naming the account of the transfer that waits. */
internal fun transferSideWaitingMessage(accountName: String?): UiText =
    if (accountName == null) {
        uiText(Res.string.session_transaction_transfer_side_waiting_unnamed)
    } else {
        uiText(Res.string.session_transaction_transfer_side_waiting, accountName)
    }

/** What a selection leaves out: bills waiting to be posted, other sides of waiting transfers, and sides whose transfer is selected too. */
internal class WaitingSelection(
    val bills: Set<String>,
    val sides: Set<String>,
    val together: Set<String>,
) {
    val leftOut: Set<String> get() = bills + sides
}

internal suspend fun LocalBudgetRepository.waitingSelection(
    budgetId: String,
    ids: Collection<String>,
): WaitingSelection {
    val bills = waitingPostedBillIds(budgetId, ids)
    val sides = waitingTransferSideIds(budgetId, ids.filterNot { it in bills })
    val together = sides.filterValues { it in ids }.keys
    return WaitingSelection(bills, sides.keys - together, together)
}
