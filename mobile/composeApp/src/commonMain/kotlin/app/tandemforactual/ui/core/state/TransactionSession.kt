package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.platformTodayIsoDate

internal fun AppState.clearTransactionSession() {
    selectedTransactionRecordId = ""
    selectedTransactionAccountId = ""
    selectedTransactionPayeeId = ""
    selectedTransactionCategoryId = ""
    selectedTransactionDate = ""
    selectedTransactionAccountName = ""
    selectedTransactionPayeeName = ""
    selectedTransactionCategoryName = ""
    selectedConflictOperationId = ""
    actualPassword = ""
    encryptedPassword = ""
    transactionAmount = formatAmount(0)
    transactionAccount = ""
    newTransactionAccountId = ""
    newTransactionInitialAccountId = ""
    newTransactionInitialAccountName = ""
    transactionPayee = ""
    newTransactionPayeeId = ""
    transactionCategory = ""
    newTransactionCategoryId = ""
    transactionDate = platformTodayIsoDate()
    newTransactionInitialDate = ""
    transactionType = SPENDING
    transactionNotes = ""
    selectedTransactionAmountMinor = null
    selectedTransactionNotes = ""
    selectedTransactionIsLive = false
    selectedTransactionIsTransfer = false
    conflictChoice = ""
}
