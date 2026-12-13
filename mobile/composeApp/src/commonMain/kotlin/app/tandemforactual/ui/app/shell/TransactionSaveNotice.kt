package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.BALANCE_CURRENT_COLUMN
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.CategoryEntry
import app.tandemforactual.ui.core.session.transactions.balanceAfterSave
import app.tandemforactual.ui.core.session.transactions.categoryChange
import app.tandemforactual.ui.core.session.transactions.categorySaveFeedback
import app.tandemforactual.ui.core.session.transactions.mainCategory
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_save_in_month
import app.tandemforactual.ui.generated.resources.session_save_this_month
import kotlinx.coroutines.CancellationException

/** What the form will save into categories; transfers and off-budget accounts touch none. */
internal fun AppState.formCategoryEntries(mobileSession: TandemMobileSession): List<CategoryEntry> {
    if (transactionType == TRANSFER || mobileSession.isOffBudget(newTransactionAccountId)) return emptyList()
    val month = monthIdOf(transactionDate)
    val income = transactionType == INCOME
    val split = transactionSplit
    val amount = parseAmountMinorUnits(transactionAmount)?.let { kotlin.math.abs(it) }
    val category = newTransactionCategoryId.takeIf(String::isNotBlank)
    return when {
        split != null -> {
            split.signedLines({ parseAmountMinorUnits(it) }, income).map { (line, lineCategory) ->
                CategoryEntry(lineCategory, month, line)
            }
        }

        amount != null && category != null -> {
            listOf(CategoryEntry(category, month, if (income) amount else -amount))
        }

        else -> {
            emptyList()
        }
    }
}

/** What the transaction being edited had in categories when it was opened. */
internal fun AppState.savedCategoryEntries(mobileSession: TandemMobileSession): List<CategoryEntry> {
    val amount = selectedTransactionAmountMinor ?: return emptyList()
    if (selectedTransactionIsTransfer || mobileSession.isOffBudget(selectedTransactionAccountId)) return emptyList()
    val month = monthIdOf(selectedTransactionDate)
    val split = selectedTransactionSplit
    val category = selectedTransactionCategoryId.takeIf(String::isNotBlank)
    return when {
        split != null -> {
            split.signedLines({ parseAmountMinorUnits(it) }, amount > 0).map { (line, lineCategory) ->
                CategoryEntry(lineCategory, month, line)
            }
        }

        category != null -> {
            listOf(CategoryEntry(category, month, amount))
        }

        else -> {
            emptyList()
        }
    }
}

private fun TandemMobileSession.isOffBudget(accountId: String): Boolean =
    accountRecords.firstOrNull { it.recordId == accountId }?.recordBody().isOffBudgetAccount()

/** The category a save is reported against, with its month as it was before the save. */
internal class CategorySaveNotice(
    private val budgetId: String,
    private val main: CategoryEntry,
    private val otherCategories: Int,
    private val changeMinor: Long,
    private val beforeJson: String?,
    private val account: Pair<String, Long>?,
) {
    /** Shows the category's balance for the month the transaction is in, once the save went through. */
    suspend fun show(
        state: AppState,
        mobileSession: TandemMobileSession,
    ) {
        if (!state.balanceAfterSaveEnabled) return
        val afterJson = mobileSession.budgetMonthJson(budgetId, main.month)
        val (balance, estimated) = balanceAfterSave(main.categoryId, beforeJson, afterJson, changeMinor) ?: return
        val name = mobileSession.categoryRecords.firstOrNull { it.recordId == main.categoryId }?.recordName() ?: return
        val feedback =
            categorySaveFeedback(
                categoryName = name,
                otherCategories = otherCategories,
                balanceMinor = balance,
                estimated = estimated,
                hideAmounts = state.privacyModeEnabled,
                monthPhrase = monthPhrase(main.month),
                format = { state.formatCurrency(it) },
                account = account,
            )
        mobileSession.transactions.showSaveNotice(
            budgetId,
            feedback.title,
            feedback.text,
            if (feedback.over) InlineMessageKind.WARNING else InlineMessageKind.SUCCESS,
            feedback.detail,
        )
    }

    companion object {
        /** Reads the month before saving, so the balance afterwards can be told apart from one still waiting to sync. */
        suspend fun prepare(
            budgetId: String,
            mobileSession: TandemMobileSession,
            before: List<CategoryEntry>,
            after: List<CategoryEntry>,
            accountChange: Pair<String, Long>? = null,
        ): CategorySaveNotice? {
            val (main, others) = mainCategory(after) ?: return null
            val record = mobileSession.categoryRecords.firstOrNull { it.recordId == main.categoryId } ?: return null
            if (record.recordBody()?.booleanValue(IS_INCOME_COLUMN) == true) return null
            val change = categoryChange(main.categoryId, main.month, before, after)
            val account =
                accountChange?.let { (accountId, amount) ->
                    val record = mobileSession.accountRecords.firstOrNull { it.recordId == accountId }
                    val balance = record?.recordBody()?.longValue(BALANCE_CURRENT_COLUMN) ?: return@let null
                    (record.recordName() ?: return@let null) to balance + amount
                }
            return CategorySaveNotice(budgetId, main, others, change, mobileSession.budgetMonthJson(budgetId, main.month), account)
        }
    }
}

private suspend fun TandemMobileSession.budgetMonthJson(
    budgetId: String,
    month: String,
): String? =
    try {
        repository?.findRecord(budgetId, BUDGET_MONTH_RECORD, month)?.let { it.localJson ?: it.remoteJson }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

private fun monthPhrase(month: String): UiText {
    val thisMonth = uiText(Res.string.session_save_this_month)
    if (month == monthIdOf(platformTodayIsoDate())) return thisMonth
    val year = yearOf(month).toIntOrNull() ?: return thisMonth
    val number = month.drop(5).toIntOrNull() ?: return thisMonth
    return uiText(Res.string.session_save_in_month, formatMonth(year, number))
}
