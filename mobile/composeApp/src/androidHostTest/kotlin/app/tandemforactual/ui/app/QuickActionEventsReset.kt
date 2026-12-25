package app.tandemforactual.ui.app

/**
 * Empties the shared [QuickActionEvents] and gives it a clock that works in plain JUnit, where android's SystemClock
 * is not mocked. Every test class that opens a link or a destination calls this before and after each test.
 */
internal fun resetQuickActionEvents() {
    QuickActionEvents.consumeAddTransaction()
    QuickActionEvents.consumeReceiptScan()
    QuickActionEvents.consumeDestination()
    QuickActionEvents.consumeSharedText()
    QuickActionEvents.consumeQuickAddDraft()
    QuickActionEvents.consumeSharedReceiptPhoto()
    QuickActionEvents.consumeSharedStatement()
    QuickActionEvents.consumeRequestedAccount()
    QuickActionEvents.consumeMoveMoneyDraft()
    QuickActionEvents.consumeBillScheduleId()
    QuickActionEvents.elapsedClock = { 0L }
}
