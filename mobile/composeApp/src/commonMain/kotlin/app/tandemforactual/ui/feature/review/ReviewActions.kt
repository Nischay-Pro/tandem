@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.createdIdsAmong
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.suggestedCategoryForPayee
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.session.transactions.currentBody
import app.tandemforactual.ui.core.session.transactions.realId
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.isTransferPayee
import app.tandemforactual.ui.core.state.rememberBudgetText
import app.tandemforactual.ui.core.ui.OnOpened
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SearchSheetCard
import app.tandemforactual.ui.design.sheets.SearchSheetFrame
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.review_choose_category
import app.tandemforactual.ui.generated.resources.review_no_matching_categories
import app.tandemforactual.ui.generated.resources.review_search
import app.tandemforactual.ui.generated.resources.review_search_placeholder
import app.tandemforactual.ui.generated.resources.session_bulk_skipped_all
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/** Sets or clears a reviewed transaction's category through the regular edit path, so it queues offline like any edit. */
internal suspend fun TandemMobileSession.setReviewCategory(
    state: AppState,
    item: TransactionItem,
    categoryId: String?,
): Boolean =
    transactions.updateTransaction(
        budgetId = state.selectedBudgetId,
        transactionId = item.recordId ?: return false,
        amountText = formatAmount(abs(item.amountMinorUnits), state.budgetDisplaySettings),
        notes = item.notes,
        originalAmountMinor = item.amountMinorUnits,
        transactionType =
            when {
                item.isTransfer || isTransferPayee(item.payeeId, payeeRecords) -> TRANSFER
                item.amountMinorUnits > 0 -> INCOME
                else -> SPENDING
            },
        displaySettings = state.budgetDisplaySettings,
        accountId = item.accountId,
        payeeId = item.payeeId,
        categoryId = categoryId,
        date = item.dateIso,
        updateDetails = true,
    )

internal enum class ReviewUndo { TAKEN_BACK, LEFT_ALONE, FAILED }

/**
 * Clears the category the review gave, on the transaction as it is now, so that what a sync brought since stays. One that
 * is gone, or was given another category, is left alone.
 */
internal suspend fun TandemMobileSession.takeBackReviewCategory(
    state: AppState,
    id: String,
    categoryId: String,
): ReviewUndo {
    val repository = repository ?: return ReviewUndo.FAILED
    return recoverExpected(
        {
            val record =
                repository
                    .findRecord(state.selectedBudgetId, TRANSACTION_RECORD, id)
                    ?.takeUnless { it.remoteDeleted || it.localDeleted }
            val given = setOf(categoryId, repository.createdIdsAmong(listOf(categoryId)).realId(categoryId))
            when {
                record == null -> ReviewUndo.LEFT_ALONE
                record.categoryId == null -> ReviewUndo.TAKEN_BACK
                record.categoryId !in given -> ReviewUndo.LEFT_ALONE
                setReviewCategory(state, record.asReviewed(), null) -> ReviewUndo.TAKEN_BACK
                else -> ReviewUndo.FAILED
            }
        },
        { ReviewUndo.FAILED },
    )
}

/** What saving a category needs of a transaction, from its record. */
private fun BudgetRecordEntity.asReviewed() =
    TransactionItem(
        payee = "",
        category = "",
        dateLabel = "",
        amountMinorUnits = amountMinor ?: 0,
        icon = "",
        accountId = accountId,
        recordId = recordId,
        notes = currentBody()?.stringValue(NOTES_FIELD).orEmpty(),
        dateIso = recordDate.orEmpty(),
        payeeId = payeeId,
        isTransfer = transfer == true,
    )

/** The payee's default category, or the one last used with it. */
internal suspend fun TandemMobileSession.suggestedReviewCategory(
    budgetId: String,
    payeeId: String,
): String? = budgetEdits.suggestedCategoryForPayee(budgetId, payeeId)

/** Says that the transaction a category was chosen for changed before it could be saved. */
internal fun TandemMobileSession.showReviewSkipped(budgetId: String) {
    val count = pluralUiText(Res.plurals.session_bulk_transaction_count, 1, formatInteger(1))
    transactions.showNotice(uiText(Res.string.session_bulk_skipped_all, count), budgetId, InlineMessageKind.INFO)
}

/** Searches the budget's categories for the one a reviewed transaction belongs to. */
@Composable
internal fun ReviewCategoryPicker(
    visible: Boolean,
    categories: List<Pair<String, String>>,
    budgetId: String = "",
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var query by rememberBudgetText(budgetId, "review-search")
    OnOpened(visible, budgetId, "review-search-open") { query = "" }
    val shown = ActualPickerSearch.CATEGORIES.matches(categories, query, { it.second })
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SearchSheetCard(
            stringResource(Res.string.review_choose_category),
            onDismiss,
            field = {
                TextFieldCard(
                    stringResource(Res.string.review_search),
                    query,
                    { query = it },
                    TextFieldOptions(placeholder = stringResource(Res.string.review_search_placeholder), searchField = true),
                )
            },
            frame = SearchSheetFrame(maxWidth = 480.dp),
        ) {
            Column(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                shown.forEachIndexed { index, (id, name) ->
                    if (index > 0) DividerLine()
                    ListRow(
                        name,
                        leading = RowLeading.Category(id, name),
                        options = ListRowOptions(readable = true),
                        onClick = { onPick(id) },
                    )
                }
                if (shown.isEmpty()) {
                    ListRow(
                        stringResource(Res.string.review_no_matching_categories),
                        leading = RowLeading.Icon(Lucide.SearchX),
                    )
                }
            }
        }
    }
}
