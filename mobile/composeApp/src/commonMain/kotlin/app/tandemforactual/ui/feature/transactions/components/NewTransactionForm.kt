@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.inputs.isValidTransferDestination
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.FloatingTransactionSave
import app.tandemforactual.ui.design.templates.dismissKeypadAction
import app.tandemforactual.ui.design.templates.rememberAmountEntryState
import app.tandemforactual.ui.feature.transactions.TransactionAccountPickerDialog
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptItemsSplit
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanOverlay
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.transaction_save_add_another
import org.jetbrains.compose.resources.stringResource

/** The form for adding a transaction, with the amount keypad and receipt scanning. */
@Composable
internal fun NewTransactionForm(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
    receiptCategories: () -> CategoryPickerModel,
    onCreateTransaction: (String?, Boolean) -> Unit,
    isForeground: Boolean = true,
) {
    TransactionFormFrame { layout ->
        NewTransactionFormContent(
            state,
            navigation,
            mobileSession,
            liveAccounts,
            pickers,
            layout,
            receiptCategories,
            onCreateTransaction,
            isForeground,
        )
    }
}

@Composable
private fun NewTransactionFormContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
    layout: TransactionFormLayout,
    receiptCategories: () -> CategoryPickerModel,
    onCreateTransaction: (String?, Boolean) -> Unit,
    isForeground: Boolean,
) {
    val amountEntry = rememberAmountEntryState(keypadVisible = !layout.keypadStartsClosed)
    val offBudget = liveAccounts.isOffBudget(state.newTransactionAccountId)
    val takesCategory = rememberFormTakesCategory(state, mobileSession, offBudget)
    val foreign = rememberForeignAmountForm(state, mobileSession, amountEntry, state.transactionsAddedInARow, splitsFee = !offBudget)
    val feeSave = rememberForeignFeeSave(state, mobileSession, foreign, offBudget) { feeCategories(receiptCategories()) }
    NewTransactionKeypadEffects(state, layout, amountEntry)
    var notesFocused by remember { mutableStateOf(false) }
    TransactionFormKeyboardHandling(notesFocused, amountEntry.keypadVisible)
    val parsedAmountMinorUnits = state.parseAmountMinorUnits(state.transactionAmount)
    val amountMinorUnits = transactionAmountInputMagnitude(parsedAmountMinorUnits)
    val budgetAmountPreview = transactionBudgetAmountPreview(state, parsedAmountMinorUnits)
    val transferDestination = rememberTransferDestinationAccountId(state, mobileSession)
    val receiptScan = rememberTransactionReceiptScan(state, mobileSession, isForeground) { amountEntry.keypadVisible = false }
    LaunchedEffect(state.transactionsAddedInARow) { receiptScan.receiptLines = null }
    val dismissKeypad = dismissKeypadAction(amountEntry) { foreign.finishSum(state, editing = false) }
    val save = rememberNewTransactionSave(state, takesCategory, budgetAmountPreview, dismissKeypad, onCreateTransaction)
    val canSave = { foreign.needsRate || newTransactionCanSave(state, offBudget, takesCategory, transferDestination) }
    val saveEnabled = !mobileSession.isSavingTransaction && (amountEntry.sumWaiting || canSave())
    val saveWith = { more: Boolean ->
        foreign.saveAfterSum(state, editing = false, {}, canSave) { feeSave.beforeSave { save.request(more) } }
    }
    TransactionFormScaffold(
        layout,
        amountEntry.keypadVisible,
        state.budgetDisplaySettings.numberSeparators(),
        onNumberKeypadOpen = dismissKeypad,
        keypad = foreign.keypad(state, layout, editing = false, dismissKeypad),
    ) {
        TransactionFormPage(amountEntry.keypadVisible || notesFocused, dismissKeypad) {
            TransactionAmountHeader(state, mobileSession, amountEntry, foreign, amountMinorUnits, parsedAmountMinorUnits, dismissKeypad)
            NewTransactionTools(state, mobileSession, offBudget, receiptScan, dismissKeypad)
            val splitting = state.transactionSplit != null && state.transactionType != TRANSFER && !offBudget
            val category = save.categoryField(state)
            TransactionFormDetailsCard(state, navigation, pickers, takesCategory && !splitting, dismissKeypad, category)
            if (state.transactionType != TRANSFER && !offBudget) {
                ReceiptItemsSplit(state, receiptScan.receiptLines, receiptCategories)
                TransactionSplitCard(state, navigation, amountMinorUnits, dismissKeypad)
            }
            TransactionNotesField(state, mobileSession) { focused ->
                notesFocused = focused
                if (focused) amountEntry.keypadVisible = false
            }
            SaveAndAddAnotherButton(saveEnabled) { saveWith(true) }
        }
        NewTransactionActionBar(
            amountEntry.keypadVisible && !layout.keypadBeside,
            saveEnabled = saveEnabled,
            onCancel = {
                dismissKeypad()
                navigation.back()
            },
            onSave = saveWith,
        )
    }
    ReceiptScanOverlay(receiptScan.scanningReceipt, receiptScan.receiptPreview, receiptScan::cancel)
    NewTransactionPickers(state, liveAccounts, pickers, feeSave)
    TransactionSaveConfirmationDialogs(save.confirmations, budgetAmountPreview, save.create)
}

/**
 * Saved templates, sliding in once there is one, then split, the receipt scanner and Save as template. Save as template
 * always holds its place, so choosing a payee or typing an amount never moves the form below.
 */
@Composable
internal fun NewTransactionTools(
    state: AppState,
    mobileSession: TandemMobileSession,
    offBudget: Boolean,
    receiptScan: TransactionReceiptScanState,
    onDismissKeypad: () -> Unit,
) {
    var templateFailed by remember { mutableStateOf(false) }
    val onTemplateResult = { succeeded: Boolean -> templateFailed = !succeeded }
    val templates = mobileSession.planning.transactionTemplates
    AnimatedReveal(visible = templates.isNotEmpty()) {
        TransactionTemplatesRow(state, mobileSession, templates, onTemplateResult)
    }
    if (state.transactionType != TRANSFER) {
        TransactionToolsRow {
            if (state.transactionSplit == null && !offBudget) TransactionSplitButton(state, onDismissKeypad)
            TransactionReceiptScanButton(receiptScan, onDismissKeypad)
            SaveTemplateButton(state, mobileSession, onTemplateResult)
        }
    }
    TemplateChangeFailedMessage(templateFailed)
    if (state.transactionType == TRANSFER) return
    TransactionReceiptScanMessage(receiptScan)
    NewTransactionReceiptPhoto(state)
}

/** The form's Cancel, the same width whether adding or editing. */
@Composable
internal fun TransactionFormCancelButton(onCancel: () -> Unit) {
    TandemActionButton(
        stringResource(Res.string.setup_cancel),
        TandemActionButtonTone.NEUTRAL,
        Modifier
            .widthIn(min = 112.dp)
            .heightIn(min = 56.dp)
            .width(IntrinsicSize.Max)
            .fillMaxWidth(),
        onClick = onCancel,
    )
}

/** Cancel on the left, save on the right; long-pressing save is a shortcut for Save and add another. */
@Composable
private fun NewTransactionActionBar(
    keypadVisible: Boolean,
    saveEnabled: Boolean,
    onCancel: () -> Unit,
    onSave: (addAnother: Boolean) -> Unit,
) {
    TransactionFormActionBar(keypadVisible) {
        TransactionFormCancelButton(onCancel)
        Spacer(Modifier.weight(1f))
        FloatingTransactionSave(
            enabled = saveEnabled,
            onClick = { onSave(false) },
            onLongClick = { onSave(true) },
            onLongClickLabel = stringResource(Res.string.transaction_save_add_another),
        )
    }
}

/** Whether Save can go ahead now: an account, a positive amount, and a valid target, or a missing category that Save points at. */
private fun newTransactionCanSave(
    state: AppState,
    offBudget: Boolean,
    takesCategory: Boolean,
    transferDestinationAccountId: String?,
): Boolean {
    val parsed = state.parseAmountMinorUnits(state.transactionAmount)
    val targetReady =
        newTransactionTargetIsValid(state, offBudget, transferDestinationAccountId) || needsCategoryBeforeSave(state, takesCategory)
    return state.newTransactionAccountId.isNotBlank() && targetReady && transactionAmountInputMagnitude(parsed) > 0 && (parsed ?: 0L) > 0
}

/** The account a transfer payee moves money to, if the chosen payee is a transfer. */
@Composable
private fun rememberTransferDestinationAccountId(
    state: AppState,
    mobileSession: TandemMobileSession,
): String? =
    remember(state.newTransactionPayeeId, mobileSession.payeeRecords) {
        mobileSession.payeeRecords
            .firstOrNull { it.recordId == state.newTransactionPayeeId }
            ?.recordBody()
            ?.stringValue(TRANSFER_ACCT_COLUMN)
    }

private fun newTransactionTargetIsValid(
    state: AppState,
    offBudget: Boolean,
    transferDestinationAccountId: String?,
): Boolean {
    val split = state.transactionSplit
    return when {
        state.transactionType == TRANSFER -> {
            isValidTransferDestination(state.newTransactionAccountId, transferDestinationAccountId)
        }

        offBudget -> {
            true
        }

        split != null -> {
            split.isReady(
                transactionAmountInputMagnitude(state.parseAmountMinorUnits(state.transactionAmount)),
                state::parseAmountMinorUnits,
            )
        }

        else -> {
            state.transactionCategory.isNotBlank()
        }
    }
}

/** Closes the keypad when the screen is short, and brings it back after Save and add another. */
@Composable
private fun NewTransactionKeypadEffects(
    state: AppState,
    layout: TransactionFormLayout,
    amountEntry: AmountEntryState,
) {
    CollapseKeypadWhenShort(layout, amountEntry)
    ReturnToAmountAfterAddAnother(state, amountEntry)
}

/** The spending categories a foreign transaction fee line can go in. */
private fun feeCategories(model: CategoryPickerModel): List<LiveCategorySummary> =
    model.visibleMonthGroups.filterNot { it.isIncome }.flatMap { it.categories }

/**
 * Picks the new transaction's account, remembering it for the next one, and its date, and asks how to record a foreign
 * transaction fee.
 */
@Composable
private fun NewTransactionPickers(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
    pickers: TransactionFormPickerState,
    feeSave: ForeignFeeSave,
) {
    ForeignFeeDialogs(feeSave)
    TransactionFormDatePicker(state, pickers)
    TransactionAccountPickerDialog(
        visible = pickers.showAccountPicker,
        liveAccounts,
        state.newTransactionAccountId,
        state.transactionAccount,
        onSelect = { account ->
            state.transactionAccount = account.label
            state.newTransactionAccountId = account.id
            state.lastTransactionAccountId = account.id
            pickers.showAccountPicker = false
        },
        onDismiss = { pickers.showAccountPicker = false },
    )
}
