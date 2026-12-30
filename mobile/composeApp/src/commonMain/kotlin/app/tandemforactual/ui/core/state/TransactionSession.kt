package app.tandemforactual.ui.core.state

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.currentMonthLabel
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import kotlin.uuid.Uuid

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
    newTransactionSubmissionId = ""
    newTransactionRestoredUnchecked = false
    unlinkReplacedEntry()
    transactionType = SPENDING
    transactionNotes = ""
    selectedTransactionAmountMinor = null
    selectedTransactionNotes = ""
    selectedTransactionIsLive = false
    selectedTransactionIsTransfer = false
    conflictChoice = ""
}

/** The form's entry is a new one from here: the rejected one it came from stays, and so does nothing it marked. */
internal fun AppState.unlinkReplacedEntry() {
    replacesOperationId = ""
    replacedCategoryGone = false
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
    formSnapshots.clear()
    submissions.clearAll()
    ruleEditorRuleId = null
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

/** What a person had set up in the budget they left, kept only to give it back if the switch fails. */
internal data class BudgetViews(
    val budgetId: String,
    val searchQuery: String,
    val searchFilters: List<ActivitySearchFilter>,
)

/** The one place the open budget changes: forgets the previous budget's views, drafts and loaded lists at the same moment. */
internal fun AppState.switchBudgetId(value: String) {
    val previous = budgetIdState
    val returning = pendingBudgetSelectionOrigin?.budgetId == value
    if (previous.isNotBlank() && !returning) leftBudgetViews = BudgetViews(previous, activitySearchQuery, activitySearchFilters)
    budgetIdState = value
    forgetBudgetViews()
    leftBudgetViews?.takeIf { it.budgetId == value && returning }?.let {
        activitySearchQuery = it.searchQuery
        activitySearchFilters = it.searchFilters
    }
    onBudgetChange?.invoke()
}

/** Whether a form for adding or editing a transaction is among [openRoutes] with changes nobody saved. */
internal fun AppState.hasUnsavedTransactionDraft(openRoutes: List<AppRoute>): Boolean =
    openRoutes.any { (it == AppRoute.NEW_TRANSACTION || it == AppRoute.EDIT_TRANSACTION) && transactionFormHasUnsavedChanges(this, it) }

/** Holds a switch to [selected] for the person's answer when it would drop an unsaved transaction. */
internal fun AppState.askToDiscardDraft(
    selected: BudgetCatalogItem,
    openRoutes: List<AppRoute>,
): Boolean {
    val switching = selectedBudgetId.isNotBlank() && selectedBudgetId != selected.budgetId
    if (!switching || !hasUnsavedTransactionDraft(openRoutes)) return false
    budgetAwaitingDiscard = selected
    return true
}

/** The id the new-transaction draft saves under, made when it is first needed and kept with the draft. */
internal fun AppState.ensureSubmissionId(): String {
    if (newTransactionSubmissionId.isBlank()) newTransactionSubmissionId = Uuid.random().toString()
    return newTransactionSubmissionId
}
