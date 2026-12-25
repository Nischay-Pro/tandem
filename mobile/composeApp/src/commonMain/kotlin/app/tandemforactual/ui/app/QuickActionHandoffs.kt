package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.platform.PickedStatementFile

internal fun QuickActionEvents.consumeSharedText(): String? = sharedText.take()

internal fun QuickActionEvents.consumeSharedReceiptPhoto(): String? = sharedReceiptPhoto.take()

internal fun QuickActionEvents.consumeSharedStatement(): PickedStatementFile? = sharedStatement.take()

internal fun QuickActionEvents.consumeQuickAddDraft(): QuickAddDraft? = quickAddDraft.take()

internal fun QuickActionEvents.consumeMoveMoneyDraft(): MoveMoneyDraft? = moveMoneyDraft.take()

internal fun QuickActionEvents.consumeBillScheduleId(): String? = billScheduleId.take()

internal fun QuickActionEvents.consumeRequestedAccount(): String? = requestedAccountId.take()

/** Forgets a waiting add request with whatever it carried, when the budget can't take it. */
internal fun QuickActionEvents.dropAddTransaction() {
    consumeAddTransaction()
    consumeReceiptScan()
    consumeSharedText()
    consumeSharedReceiptPhoto()
    consumeQuickAddDraft()
    consumeRequestedAccount()
}
