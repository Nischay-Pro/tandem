@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.notesWithForeignAmount
import app.tandemforactual.data.planning.notesWithoutForeignAmount
import app.tandemforactual.data.planning.parseForeignAmountNote
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.transactionAmountNeedsFormatConfirmation
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.tags.rememberBudgetTags
import app.tandemforactual.ui.core.ui.DAY_STEPPERS_INLINE_WIDTH
import app.tandemforactual.ui.core.ui.DatePickerDialog
import app.tandemforactual.ui.core.ui.DayStepButtons
import app.tandemforactual.ui.core.ui.TagNotesField
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.TransactionAmountField
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.transactions.TransactionTypePicker
import app.tandemforactual.ui.feature.transactions.selectTransactionType
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.route_choose_payee
import app.tandemforactual.ui.generated.resources.session_amount_positive
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.transaction_category_required
import app.tandemforactual.ui.generated.resources.transactions_add_note
import app.tandemforactual.ui.generated.resources.transactions_budget_format
import app.tandemforactual.ui.generated.resources.transactions_choose_account
import app.tandemforactual.ui.generated.resources.transactions_choose_destination_account
import app.tandemforactual.ui.generated.resources.transactions_choose_source_account
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

internal fun transactionAmountInputErrorMessage(
    state: AppState,
    parsedAmount: Long?,
): UiText? =
    when {
        state.transactionAmount.isBlank() -> null
        parsedAmount == null -> transactionAmountInputError(state.transactionAmount, state.budgetDisplaySettings)
        parsedAmount < 0 -> uiText(Res.string.session_amount_positive)
        else -> null
    }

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

/** Scrolls notes into view while they are focused, hides the software keyboard while the keypad shows, and reports whether the save button should be compact. */
@Composable
internal fun transactionFormKeyboardHandling(
    notesFocused: Boolean,
    keypadVisible: Boolean,
): Boolean {
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val routeScrollState = LocalRouteScrollState.current
    LaunchedEffect(notesFocused) {
        if (notesFocused) {
            routeScrollState?.let { scroll -> snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
        }
    }
    val compactSave by remember(routeScrollState) {
        derivedStateOf { (routeScrollState?.value ?: 0) > 72 }
    }
    LaunchedEffect(keypadVisible) {
        if (keypadVisible) {
            softwareKeyboard?.hide()
        }
    }
    return compactSave
}

/** The scrolling form body; tapping outside a field dismisses the keypad. */
@Composable
internal fun ColumnScope.TransactionFormPage(
    dismissEnabled: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    PageColumn(
        verticalSpacing = 14.dp,
        modifier =
            Modifier
                .weight(1f)
                .clickable(
                    enabled = dismissEnabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
    ) {
        content()
        Spacer(Modifier.height(TandemSpacing.large))
    }
}

/** The amount, its format preview and errors, the spending/income/transfer picker and the amount's currency. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionAmountHeader(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountMinorUnits: Long,
    keypadVisible: Boolean,
    budgetAmountPreview: String?,
    transactionFieldError: String?,
    foreign: ForeignAmountForm,
    onShowKeypad: () -> Unit,
    onDismissKeypad: () -> Unit,
) {
    val entry = foreign.entry.takeIf { foreign.foreign != null }
    TransactionAmountField(
        amount = entry?.let { state.formatForeignAmount(it.amountMinor, it.digits) } ?: state.formatAmount(amountMinorUnits),
        amountMinorUnits = entry?.amountMinor ?: amountMinorUnits,
        transactionType = state.transactionType,
        showCursor = keypadVisible,
        fractionDigits = entry?.digits ?: state.amountFractionDigits,
        onShowKeypad = onShowKeypad,
    )
    budgetAmountPreview?.takeIf { entry == null }?.let { BodyText(stringResource(Res.string.transactions_budget_format, it)) }
    val transactionActionError = mobileSession.transactionWriteMessage?.resolve()
    AnimatedReveal(visible = transactionFieldError != null || transactionActionError != null) {
        TransactionFormFeedback(transactionFieldError, transactionActionError)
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
            onSelect = { type -> selectTransactionType(state, type) },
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
    }
}

/** Where the category row sits on the page, so Save can scroll to it, and whether Save found it empty. */
internal data class TransactionCategoryField(
    val missing: Boolean,
    val modifier: Modifier,
)

/** The payee, category, account and date rows, or source and destination accounts for a transfer. */
@Composable
internal fun TransactionFormDetailsCard(
    state: AppState,
    navigation: AppNavigation,
    pickers: TransactionFormPickerState,
    offBudget: Boolean,
    onDismissKeypad: () -> Unit,
    showCategory: Boolean = true,
    category: TransactionCategoryField? = null,
) {
    val chooseSource = stringResource(Res.string.transactions_choose_source_account)
    val chooseDestination = stringResource(Res.string.transactions_choose_destination_account)
    SectionCard(title = "") {
        if (state.transactionType == TRANSFER) {
            TransactionPickerRow(state.transactionAccount, chooseSource, Lucide.WalletCards) {
                onDismissKeypad()
                pickers.showAccountPicker = true
            }
            DividerLine()
            TransactionPickerRow(state.transactionPayee, chooseDestination, Lucide.WalletCards) {
                onDismissKeypad()
                navigation.open(AppRoute.CHOOSE_PAYEE)
            }
        } else {
            TransactionPickerRow(state.transactionPayee, stringResource(Res.string.route_choose_payee), Lucide.Receipt) {
                onDismissKeypad()
                navigation.open(AppRoute.CHOOSE_PAYEE)
            }
            if (!offBudget && showCategory) {
                DividerLine()
                Column(category?.modifier ?: Modifier) {
                    TransactionPickerRow(state.transactionCategory, stringResource(Res.string.route_choose_category), Lucide.Tags) {
                        onDismissKeypad()
                        navigation.open(AppRoute.CHOOSE_CATEGORY)
                    }
                    AnimatedReveal(visible = category?.missing == true) {
                        FieldErrorMessage(
                            stringResource(Res.string.transaction_category_required),
                            owner = FeedbackMessageOwner.Field(CATEGORY_FIELD),
                            modifier =
                                Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.small),
                        )
                    }
                }
            }
            DividerLine()
            TransactionPickerRow(state.transactionAccount, stringResource(Res.string.transactions_choose_account), Lucide.WalletCards) {
                onDismissKeypad()
                pickers.showAccountPicker = true
            }
        }
        DividerLine()
        TransactionDateRow(state) {
            onDismissKeypad()
            pickers.showDatePicker = true
        }
    }
}

/** The date row; its day steppers sit beside the date, or beneath it when the row is too narrow for both. */
@Composable
private fun TransactionDateRow(
    state: AppState,
    onClick: () -> Unit,
) {
    BoxWithConstraints {
        val inline = maxWidth >= DAY_STEPPERS_INLINE_WIDTH
        val steppers: @Composable RowScope.() -> Unit = { DayStepButtons(state.transactionDate) { state.transactionDate = it } }
        Column {
            TransactionPickerRow(
                displayTransactionDate(state.transactionDate),
                stringResource(Res.string.date_picker_choose_date),
                Lucide.CalendarDays,
                trailing = if (inline) steppers else null,
                onClick = onClick,
            )
            if (!inline) {
                Row(Modifier.align(Alignment.End).padding(end = TandemSpacing.large, bottom = TandemSpacing.small), content = steppers)
            }
        }
    }
}

/** The multi-line notes field; focusing it hides the keypad. */
@Composable
internal fun TransactionNotesField(
    state: AppState,
    mobileSession: TandemMobileSession,
    onFocusedChange: (Boolean) -> Unit,
) {
    val tags by rememberBudgetTags(mobileSession, state.selectedBudgetId)
    TagNotesField(
        stringResource(Res.string.sync_field_notes),
        notesWithoutForeignAmount(state.transactionNotes),
        { state.transactionNotes = notesWithForeignAmount(it, parseForeignAmountNote(state.transactionNotes)) },
        tags,
        TextFieldOptions(
            placeholder = stringResource(Res.string.transactions_add_note),
            singleLine = false,
            onFocusedChange = onFocusedChange,
        ),
    )
}

/** The bar under the form that holds its cancel or delete and save actions. */
@Composable
internal fun TransactionFormActionBar(
    keypadVisible: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().reservesNoticeSpace().padding(bottom = if (keypadVisible) 0.dp else 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    tandemPalette.surface,
                ).padding(horizontal = TandemSpacing.large + TandemSpacing.xxSmall, vertical = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The date picker shared by new and edited transactions. */
@Composable
internal fun TransactionFormDatePicker(
    state: AppState,
    pickers: TransactionFormPickerState,
) {
    DatePickerDialog(
        visible = pickers.showDatePicker,
        initialDate = state.transactionDate,
        onDismiss = { pickers.showDatePicker = false },
        onSelect = {
            state.transactionDate = it
            pickers.showDatePicker = false
        },
    )
}

internal fun List<LiveAccountSummary>.isOffBudget(accountId: String?): Boolean = firstOrNull { it.id == accountId }?.offBudget == true

/** The transaction's tools side by side under the amount: split, and on a new transaction, receipt scanning. */
@Composable
internal fun TransactionToolsRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
