@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.FloatingTransactionSave
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.transactions.TransactionAccountPickerDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.swipe_delete
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The selected transaction as last saved, and whether "Saved" feedback is showing. */
internal class EditTransactionBaseline(
    state: AppState,
) {
    var originalAmountMinor by mutableStateOf(state.selectedTransactionAmountMinor)
    var originalTransactionType by mutableStateOf(
        when {
            state.selectedTransactionIsTransfer -> TRANSFER
            (state.selectedTransactionAmountMinor ?: 0L) < 0 -> SPENDING
            else -> INCOME
        },
    )
    var originalNotes by mutableStateOf(state.selectedTransactionNotes)
    var savedFeedback by mutableStateOf(false)

    fun hasChanges(
        state: AppState,
        parsedAmount: Long?,
    ): Boolean {
        val baselineAmount = originalAmountMinor?.let { kotlin.math.abs(it) }
        return parsedAmount != baselineAmount ||
            state.transactionType != originalTransactionType ||
            state.transactionNotes != originalNotes ||
            state.newTransactionAccountId != state.selectedTransactionAccountId ||
            state.newTransactionPayeeId != state.selectedTransactionPayeeId ||
            state.newTransactionCategoryId != state.selectedTransactionCategoryId ||
            state.transactionDate != state.selectedTransactionDate ||
            state.transactionSplit != state.selectedTransactionSplit
    }

    fun markSaved(state: AppState) {
        originalAmountMinor = state.selectedTransactionAmountMinor
        originalTransactionType = state.transactionType
        originalNotes = state.selectedTransactionNotes
        savedFeedback = true
    }
}

/** Shows the saved tick briefly after a save. */
@Composable
private fun SavedFeedbackTimer(baseline: EditTransactionBaseline) {
    LaunchedEffect(baseline.savedFeedback) {
        if (baseline.savedFeedback) {
            delay(900)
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
    offBudget: Boolean,
    amountMinorUnits: Long,
    onDismissKeypad: () -> Unit,
) {
    val splittable = state.transactionType != TRANSFER && !offBudget
    if (splittable && state.transactionSplit == null) TransactionToolsRow { TransactionSplitButton(state, onDismissKeypad) }
    TransactionFormDetailsCard(
        state,
        navigation,
        pickers,
        offBudget,
        onDismissKeypad,
        showCategory =
            !splittable || state.transactionSplit == null,
    )
    if (splittable) TransactionSplitCard(state, navigation, amountMinorUnits, onDismissKeypad)
}

/** A positive amount, and a split, if there is one, that adds up to it; or a missing rate, which Save asks for. */
private fun editAmountIsValid(
    state: AppState,
    parsedAmount: Long?,
    amountMinorUnits: Long,
    foreign: ForeignAmountForm,
): Boolean {
    if (foreign.needsRate) return true
    return parsedAmount != null &&
        parsedAmount in 1..MAX_TRANSACTION_AMOUNT_MINOR_UNITS &&
        state.transactionSplit?.isReady(amountMinorUnits, state::parseAmountMinorUnits) != false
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
    val confirmations = rememberTransactionSaveConfirmationState(state.selectedTransactionRecordId)
    val amountEntry = rememberTransactionAmountEntryState(state.selectedTransactionRecordId, keypadVisible = false)
    val foreign = rememberForeignAmountForm(state, mobileSession, amountEntry, state.selectedTransactionRecordId)
    CollapseKeypadWhenShort(layout, amountEntry)
    var notesFocused by remember { mutableStateOf(false) }
    val parsedAmount = state.parseAmountMinorUnits(state.transactionAmount)
    val amountMinorUnits = transactionAmountInputMagnitude(parsedAmount ?: state.selectedTransactionAmountMinor)
    val budgetAmountPreview = transactionBudgetAmountPreview(state, parsedAmount)
    val compactSave = transactionFormKeyboardHandling(notesFocused, amountEntry.keypadVisible)
    val dismissKeypad = dismissKeypadAction(amountEntry)
    val saveEditTransaction: (String?) -> Unit = { confirmedFutureDate ->
        onSaveTransaction(confirmedFutureDate) { saved -> if (saved) baseline.markSaved(state) }
    }
    val hasChanges = baseline.hasChanges(state, parsedAmount)
    SavedFeedbackTimer(baseline)
    TransactionFormScaffold(
        layout,
        amountEntry.keypadVisible,
        keypad = foreign.keypad(state, layout, editing = true, dismissKeypad),
    ) {
        TransactionFormPage(amountEntry.keypadVisible || notesFocused, dismissKeypad) {
            TransactionAmountHeader(
                state,
                mobileSession,
                amountMinorUnits,
                amountEntry.keypadVisible,
                budgetAmountPreview,
                (transactionAmountInputErrorMessage(state, parsedAmount) ?: amountEntry.amountEntryMessage)?.resolve(),
                foreign,
                onShowKeypad = { amountEntry.keypadVisible = true },
                onDismissKeypad = dismissKeypad,
            )
            EditTransactionDetails(
                state,
                navigation,
                pickers,
                liveAccounts.isOffBudget(state.newTransactionAccountId),
                amountMinorUnits,
                dismissKeypad,
            )
            TransactionNotesField(state, mobileSession) { focused ->
                notesFocused = focused
                if (focused) amountEntry.keypadVisible = false
            }
        }
        EditTransactionActionBar(
            amountEntry.keypadVisible && !layout.keypadBeside,
            deleteEnabled = !mobileSession.isSavingTransaction,
            saveVisible = hasChanges || baseline.savedFeedback,
            compactSave = compactSave || baseline.savedFeedback,
            saveEnabled =
                hasChanges && !mobileSession.isSavingTransaction && editAmountIsValid(state, parsedAmount, amountMinorUnits, foreign),
            saved = baseline.savedFeedback,
            onDelete = {
                dismissKeypad()
                onDeleteTransaction { deleted -> if (deleted) navigation.backToList() }
            },
            onSave = {
                dismissKeypad()
                foreign.unlessRateMissing { confirmations.requestSave(state.transactionDate, budgetAmountPreview, saveEditTransaction) }
            },
        )
    }
    EditTransactionAccountPicker(state, liveAccounts, pickers)
    TransactionFormDatePicker(state, pickers)
    TransactionSaveConfirmationDialogs(confirmations, budgetAmountPreview, saveEditTransaction)
}

/** Delete on the left; save on the right while there are changes or "Saved" is showing. */
@Composable
private fun EditTransactionActionBar(
    keypadVisible: Boolean,
    deleteEnabled: Boolean,
    saveVisible: Boolean,
    compactSave: Boolean,
    saveEnabled: Boolean,
    saved: Boolean,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    TransactionFormActionBar(keypadVisible) {
        TandemActionButton(
            stringResource(Res.string.swipe_delete),
            TandemActionButtonTone.DESTRUCTIVE,
            modifier = Modifier.weight(1f),
            icon = Lucide.Trash2,
            enabled = deleteEnabled,
            onClick = onDelete,
        )
        if (saveVisible) Spacer(Modifier.width(TandemSpacing.small))
        AnimatedVisibility(
            visible = saveVisible,
            enter = tandemFadeEnter(tandemReduceMotion),
            exit = tandemFadeExit(tandemReduceMotion),
        ) {
            FloatingTransactionSave(compact = compactSave, enabled = saveEnabled, saved = saved, onClick = onSave)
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
