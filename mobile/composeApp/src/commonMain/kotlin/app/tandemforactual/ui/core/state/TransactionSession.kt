package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.currentMonthLabel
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

/** Forgets everything a screen holds of the budget that was open: chosen records, search, filters, caches and scroll places. */
internal fun AppState.forgetBudgetViews() {
    paneMemory.clear()
    choosingStatementAccount = false
    statementPickAccountId = null
    reportsBudgetId = ""
    reportsMonthId = currentMonthId()
    selectedReportKindName = ReportKind.SPENDING_BY_CATEGORY.name
    selectedAccountId = ""
    selectedCategoryGroupId = ""
    selectedCategoryId = ""
    selectedMonth = currentMonthLabel()
    selectedMonthId = currentMonthId()
    pendingScheduleToOpenId = null
    pendingScheduleEditId = null
    pendingScheduleSeed = null
    categoryEditRequested = false
    categoryMoveMoneyRequest = null
    budgetSheetRequest = null
    val actual = actualPassword
    val encrypted = encryptedPassword
    clearTransactionSession()
    actualPassword = actual
    encryptedPassword = encrypted
    activitySearchQuery = ""
    activitySearchFilters = emptyList()
    rulesReferenceFilter = null
    activitySearchCache = null
    activitySearchResultCache = null
    scrollPositions.clear()
    lazyScrollPositions.clear()
}
