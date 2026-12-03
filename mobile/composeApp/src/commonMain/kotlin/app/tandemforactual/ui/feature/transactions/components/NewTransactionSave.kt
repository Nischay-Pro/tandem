package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Whether saving has to wait for a category: spending or income on a budget account that isn't split. */
internal fun needsCategoryBeforeSave(
    state: AppState,
    offBudget: Boolean,
): Boolean = state.transactionType != "Transfer" && !offBudget && state.transactionSplit == null && state.transactionCategory.isBlank()

/** Save on the new-transaction form: a missing category is pointed out instead, and Save and add another keeps the form open. */
@OptIn(ExperimentalFoundationApi::class)
internal class NewTransactionSave(
    val confirmations: TransactionSaveConfirmationState,
    val needsCategory: Boolean,
    private val categoryMissing: MutableState<Boolean>,
    private val addAnother: MutableState<Boolean>,
    private val categoryRequester: BringIntoViewRequester,
    private val haptics: TandemHaptics,
    private val scope: CoroutineScope,
    private val save: (addAnother: Boolean) -> Unit,
    private val onCreateTransaction: (String?, Boolean) -> Unit,
) {
    val create: (String?) -> Unit = { confirmedFutureDate -> onCreateTransaction(confirmedFutureDate, addAnother.value) }

    fun categoryField(state: AppState): TransactionCategoryField =
        TransactionCategoryField(
            missing = categoryMissing.value && state.transactionCategory.isBlank(),
            modifier = Modifier.bringIntoViewRequester(categoryRequester),
        )

    fun request(addAnother: Boolean) {
        if (needsCategory) {
            categoryMissing.value = true
            haptics.perform(HapticEvent.REJECT)
            scope.launch { categoryRequester.bringIntoView() }
            return
        }
        categoryMissing.value = false
        this.addAnother.value = addAnother
        save(addAnother)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberNewTransactionSave(
    state: AppState,
    offBudget: Boolean,
    budgetAmountPreview: String?,
    dismissKeypad: () -> Unit,
    onCreateTransaction: (String?, Boolean) -> Unit,
): NewTransactionSave {
    val confirmations = rememberTransactionSaveConfirmationState()
    val categoryMissing = rememberSaveable { mutableStateOf(false) }
    val addAnother = rememberSaveable { mutableStateOf(false) }
    val categoryRequester = remember { BringIntoViewRequester() }
    val haptics = rememberTandemHaptics()
    val scope = rememberCoroutineScope()
    return NewTransactionSave(
        confirmations = confirmations,
        needsCategory = needsCategoryBeforeSave(state, offBudget),
        categoryMissing = categoryMissing,
        addAnother = addAnother,
        categoryRequester = categoryRequester,
        haptics = haptics,
        scope = scope,
        save = { another ->
            if (!another) dismissKeypad()
            confirmations.requestSave(state.transactionDate, budgetAmountPreview) { date -> onCreateTransaction(date, another) }
        },
        onCreateTransaction = onCreateTransaction,
    )
}
