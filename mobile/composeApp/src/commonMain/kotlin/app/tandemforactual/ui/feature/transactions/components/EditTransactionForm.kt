@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.FloatingTransactionSave
import app.tandemforactual.ui.design.templates.FormCancelButton
import app.tandemforactual.ui.design.templates.dismissKeypadAction
import app.tandemforactual.ui.design.templates.rememberAmountEntryState
import app.tandemforactual.ui.feature.transactions.TransactionAccountPickerDialog
import app.tandemforactual.ui.feature.transactions.TransactionDeleteDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.swipe_delete
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Shows the saved tick briefly after a save. */
@Composable
private fun SavedFeedbackTimer(baseline: EditTransactionBaseline) {
    LaunchedEffect(baseline.savedFeedback) {
        if (baseline.savedFeedback) {
            delay(SAVED_FEEDBACK_MILLIS)
            baseline.savedFeedback = false
        }
    }
}

/** The payee, category or split, account and date of the transaction being edited. */
@Composable
private fun EditTransactionDetails(
    state: AppState,
    navigation: AppNavigation,
    pickers: TransactionFormPickerState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    amountMinorUnits: Long,
    onDismissKeypad: () -> Unit,
) {
    val offBudget = liveAccounts.isOffBudget(state.newTransactionAccountId)
    val takesCategory = rememberFormTakesCategory(state, mobileSession, offBudget)
    val splittable = state.transactionType != TRANSFER
    if (splittable && state.transactionSplit == null) TransactionToolsRow { TransactionSplitButton(state, onDismissKeypad) }
    TransactionFormDetailsCard(
        state,
        navigation,
        pickers,
        showCategory = takesCategory && (!splittable || state.transactionSplit == null),
        onDismissKeypad,
    )
    if (splittable) TransactionSplitCard(state, navigation, amountMinorUnits, onDismissKeypad, offBudget)
}

/**
 * An amount and a split, if there is one, that adds up to it and gives each line a category unless the account is
 * [offBudget]; or a missing rate, which Save asks for. Zero is fine, as in Actual, unless [editNeedsAmount].
 */
private fun editAmountIsValid(
    state: AppState,
    parsedAmount: Long?,
    amountMinorUnits: Long,
    foreign: ForeignAmountForm,
    offBudget: Boolean,
): Boolean {
    if (foreign.needsRate) return true
    val lowest = if (state.editNeedsAmount) 1L else 0L
    return parsedAmount != null &&
        parsedAmount in lowest..MAX_TRANSACTION_AMOUNT_MINOR_UNITS &&
        state.transactionSplit?.isReady(amountMinorUnits, state::parseAmountMinorUnits, needsCategories = !offBudget) != false
}

/** Whether Save can go ahead with the amount as it is now: something changed and the amount and any split are valid. */
private fun editCanSave(
    state: AppState,
    baseline: EditTransactionBaseline,
    foreign: ForeignAmountForm,
    offBudget: Boolean,
): Boolean {
    val parsed = state.parseAmountMinorUnits(state.transactionAmount)
    val magnitude = transactionAmountInputMagnitude(parsed ?: state.selectedTransactionAmountMinor)
    return baseline.hasChanges(state, parsed) && editAmountIsValid(state, parsed, magnitude, foreign, offBudget)
}

/** The form for editing the selected transaction, with the amount keypad, delete and save. */
@Composable
internal fun EditTransactionForm(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
    onSaveTransaction: (String?, (Boolean) -> Unit) -> Unit,
    onDeleteTransaction: ((Boolean) -> Unit) -> Unit,
) {
    TransactionFormFrame { layout ->
        EditTransactionFormContent(state, navigation, mobileSession, liveAccounts, pickers, layout, onSaveTransaction, onDeleteTransaction)
    }
}

/** Saves the edit and, once it's saved, marks the form clean and closes it. */
private fun editSaveAction(
    state: AppState,
    navigation: AppNavigation,
    baseline: EditTransactionBaseline,
    onSaveTransaction: (String?, (Boolean) -> Unit) -> Unit,
): (String?) -> Unit =
    { confirmedFutureDate ->
        onSaveTransaction(confirmedFutureDate) { saved ->
            if (saved) {
                baseline.markSaved(state)
                navigation.back()
            }
        }
    }

@Composable
private fun EditTransactionFormContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
    layout: TransactionFormLayout,
    onSaveTransaction: (String?, (Boolean) -> Unit) -> Unit,
    onDeleteTransaction: ((Boolean) -> Unit) -> Unit,
) {
    val baseline = remember(state.selectedTransactionRecordId) { EditTransactionBaseline(state) }
    val offBudget = liveAccounts.isOffBudget(state.newTransactionAccountId)
    val confirmations = rememberTransactionSaveConfirmationState(state.selectedTransactionRecordId)
    val amountEntry = rememberAmountEntryState(state.selectedTransactionRecordId, keypadVisible = false)
    val foreign = rememberForeignAmountForm(state, mobileSession, amountEntry, state.selectedTransactionRecordId)
    CollapseKeypadWhenShort(layout, amountEntry)
    var notesFocused by remember { mutableStateOf(false) }
    val parsedAmount = state.parseAmountMinorUnits(state.transactionAmount)
    val amountMinorUnits = transactionAmountInputMagnitude(parsedAmount ?: state.selectedTransactionAmountMinor)
    val budgetAmountPreview = transactionBudgetAmountPreview(state, parsedAmount)
    TransactionFormKeyboardHandling(notesFocused, amountEntry.keypadVisible)
    val dismissKeypad = dismissKeypadAction(amountEntry) { foreign.finishSum(state, editing = true) }
    val saveEditTransaction = editSaveAction(state, navigation, baseline, onSaveTransaction)
    val canSave = { editCanSave(state, baseline, foreign, offBudget) }
    SavedFeedbackTimer(baseline)
    TransactionFormScaffold(
        layout,
        amountEntry.keypadVisible,
        state.budgetDisplaySettings.numberSeparators(),
        onNumberKeypadOpen = dismissKeypad,
        onEscapeKeypad = dismissKeypad,
        keypad = foreign.keypad(state, layout, editing = true, dismissKeypad),
        actionBar = {
            EditTransactionActionBar(
                amountEntry.keypadVisible && !layout.keypadBeside,
                saveEnabled = !mobileSession.isSavingTransaction && (amountEntry.sumWaiting || canSave()),
                saved = baseline.savedFeedback,
                onCancel = {
                    dismissKeypad()
                    navigation.back()
                },
                onSave = {
                    foreign.saveAfterSum(state, editing = true, dismissKeypad, canSave) {
                        confirmations.requestSave(state.transactionDate, budgetAmountPreview, saveEditTransaction)
                    }
                },
            )
        },
    ) {
        TransactionFormPage(amountEntry.keypadVisible || notesFocused, dismissKeypad) {
            TransactionAmountHeader(state, mobileSession, amountEntry, foreign, amountMinorUnits, parsedAmount, dismissKeypad, true)
            EditTransactionDetails(state, navigation, pickers, mobileSession, liveAccounts, amountMinorUnits, dismissKeypad)
            TransactionNotesField(state, mobileSession) { focused ->
                notesFocused = focused
                if (focused) amountEntry.keypadVisible = false
            }
            EditTransactionDeleteButton(enabled = !mobileSession.isSavingTransaction) {
                dismissKeypad()
                onDeleteTransaction { deleted -> if (deleted) navigation.backToList() }
            }
        }
    }
    EditTransactionAccountPicker(state, liveAccounts, pickers)
    TransactionFormDatePicker(state, pickers)
    TransactionSaveConfirmationDialogs(confirmations, budgetAmountPreview, saveEditTransaction)
}

/** Cancel on the left and save on the right, as when adding a transaction; save turns on once something changes. */
@Composable
private fun EditTransactionActionBar(
    keypadVisible: Boolean,
    saveEnabled: Boolean,
    saved: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    TransactionFormActionBar(keypadVisible) {
        FormCancelButton(onCancel)
        Spacer(Modifier.weight(1f))
        FloatingTransactionSave(enabled = saveEnabled, saved = saved, onClick = onSave)
    }
}

/** Deletes the transaction once confirmed, at the end of the form and away from Save. */
@Composable
private fun EditTransactionDeleteButton(
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    TandemActionButton(
        stringResource(Res.string.swipe_delete),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = enabled,
        onClick = { confirming = true },
    )
    if (confirming) {
        TransactionDeleteDialog(onDismissRequest = { confirming = false }) {
            confirming = false
            onDelete()
        }
    }
}

/** Picks the edited transaction's account. */
@Composable
private fun EditTransactionAccountPicker(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
) {
    TransactionAccountPickerDialog(
        visible = pickers.showAccountPicker,
        liveAccounts,
        state.newTransactionAccountId,
        state.transactionAccount,
        onSelect = { account ->
            state.transactionAccount = account.label
            state.newTransactionAccountId = account.id
            pickers.showAccountPicker = false
        },
        onDismiss = { pickers.showAccountPicker = false },
    )
}

private const val SAVED_FEEDBACK_MILLIS = 900L
