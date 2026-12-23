@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_save_add_another
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Whether saving has to wait for a category: the transaction [takesCategory] and isn't split. */
internal fun needsCategoryBeforeSave(
    state: AppState,
    takesCategory: Boolean,
): Boolean = takesCategory && state.transactionSplit == null && state.transactionCategory.isBlank()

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
    takesCategory: Boolean,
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
        needsCategory = needsCategoryBeforeSave(state, takesCategory),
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

/** After Save and add another, brings the form back to the top with the keypad open for the next amount. */
@Composable
internal fun ReturnToAmountAfterAddAnother(
    state: AppState,
    amountEntry: AmountEntryState,
) {
    val scroll = LocalRouteScrollState.current
    val focusManager = LocalFocusManager.current
    val reduceMotion by rememberUpdatedState(tandemReduceMotion)
    LaunchedEffect(state, scroll) {
        snapshotFlow { state.transactionsAddedInARow }
            .drop(1)
            .collect {
                focusManager.clearFocus()
                amountEntry.keypadVisible = true
                when {
                    scroll == null -> Unit
                    reduceMotion -> scroll.scrollTo(0)
                    else -> scroll.animateScrollTo(0)
                }
            }
    }
}

@Composable
internal fun SaveAndAddAnotherButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.transaction_save_add_another),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        onClick = onClick,
    )
}
