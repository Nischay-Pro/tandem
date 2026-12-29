@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionAmountNeedsFormatConfirmation
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.TransactionAmountField
import app.tandemforactual.ui.design.templates.pendingExpression
import app.tandemforactual.ui.design.templates.showKeypad
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.transactions.TransactionTypePicker
import app.tandemforactual.ui.feature.transactions.selectTransactionType
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_amount_above_zero
import app.tandemforactual.ui.generated.resources.session_amount_positive
import app.tandemforactual.ui.generated.resources.transactions_budget_format
import org.jetbrains.compose.resources.stringResource

internal fun transactionBudgetAmountPreview(
    state: AppState,
    parsedAmount: Long?,
): String? =
    parsedAmount
        ?.takeIf {
            it > 0 &&
                transactionAmountNeedsFormatConfirmation(
                    state.transactionAmount,
                    it,
                    state.budgetDisplaySettings,
                )
        }?.let(state::formatCurrency)

/** The amount, its format preview and errors, the spending/income/transfer picker and the amount's currency. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionAmountHeader(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountEntry: AmountEntryState,
    foreign: ForeignAmountForm,
    amountMinorUnits: Long,
    parsedAmount: Long?,
    onDismissKeypad: () -> Unit,
    editing: Boolean = false,
) {
    val budgetAmountPreview = transactionBudgetAmountPreview(state, parsedAmount)
    val fold = LocalKeypadFold.current
    LaunchedEffect(amountEntry.keypadVisible) { if (!amountEntry.keypadVisible) amountEntry.amountEntryNote = null }
    val transactionFieldError =
        (
            transactionAmountInputErrorMessage(
                state,
                parsedAmount,
                editing,
            ) ?: amountEntry.amountEntryMessage
        )?.resolve()
    val entry = foreign.entry.takeIf { foreign.foreign != null }
    val format: (Long) -> String = { minor -> entry?.let { state.formatForeignAmount(minor, it.digits) } ?: state.formatAmount(minor) }
    val digits = entry?.digits ?: state.amountFractionDigits
    TransactionAmountField(
        amount = format(entry?.amountMinor ?: amountMinorUnits),
        amountMinorUnits = entry?.amountMinor ?: amountMinorUnits,
        transactionType = state.transactionType,
        showCursor = amountEntry.keypadVisible,
        fractionDigits = digits,
        onShowKeypad = {
            fold.unfold()
            amountEntry.showKeypad(entry?.amountMinor ?: amountMinorUnits)
        },
        selected = amountEntry.amountSelected,
        expression =
            amountEntry.pendingExpression(digits) { typed ->
                format(if (entry == null) storedHundredths(typed, digits) ?: 0L else typed)
            },
        errorMessage = transactionFieldError,
    )
    budgetAmountPreview?.takeIf { entry == null }?.let { BodyText(stringResource(Res.string.transactions_budget_format, it)) }
    val transactionActionError = mobileSession.transactionWriteMessage?.resolve()
    val note = amountEntry.amountEntryNote?.resolve()
    AnimatedReveal(visible = transactionFieldError != null || transactionActionError != null || note != null) {
        TransactionFormFeedback(transactionFieldError, transactionActionError, note)
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        TransactionTypePicker(
            state.transactionType,
            allowTransfer = true,
            onBeforeOpen = onDismissKeypad,
            onSelect = { type ->
                amountEntry.amountEntryNote = null
                selectTransactionType(state, type)
            },
        )
        AmountCurrencyChip(foreign, onBeforeOpen = onDismissKeypad)
    }
    ForeignAmountDetails(state, foreign)
    AmountCurrencyPicker(state, foreign)
    ForeignRatePrompt(state, foreign)
}

@Composable
private fun TransactionFormFeedback(
    fieldError: String?,
    actionError: String?,
    note: String?,
) {
    when {
        fieldError != null -> {
            FieldErrorMessage(fieldError, owner = FeedbackMessageOwner.Field(AMOUNT_FIELD))
        }

        actionError != null -> {
            InlineMessage(
                actionError,
                InlineMessageKind.ERROR,
                owner = FeedbackMessageOwner.Action("transaction.save"),
            )
        }

        note != null -> {
            InlineMessage(note, InlineMessageKind.INFO, owner = FeedbackMessageOwner.Field(AMOUNT_FIELD))
        }
    }
}

/** A transfer at zero would forget which way its money goes, and a split, or one being removed, needs a total to divide. */
internal val AppState.editNeedsAmount: Boolean
    get() = transactionType == TRANSFER || transactionSplit != null || selectedTransactionSplit != null

private fun transactionAmountInputErrorMessage(
    state: AppState,
    parsedAmount: Long?,
    editing: Boolean,
): UiText? =
    when {
        state.transactionAmount.isBlank() -> null
        parsedAmount == null -> transactionAmountInputError(state.transactionAmount, state.budgetDisplaySettings)
        parsedAmount < 0 -> uiText(Res.string.session_amount_positive)
        parsedAmount == 0L && editing && state.editNeedsAmount -> uiText(Res.string.session_amount_above_zero)
        else -> null
    }
