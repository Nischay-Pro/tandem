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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.notesWithForeignAmount
import app.tandemforactual.data.planning.notesWithoutForeignAmount
import app.tandemforactual.data.planning.parseForeignAmountNote
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.tags.rememberBudgetTags
import app.tandemforactual.ui.core.ui.DAY_STEPPERS_INLINE_WIDTH
import app.tandemforactual.ui.core.ui.DatePickerDialog
import app.tandemforactual.ui.core.ui.DayStepButtons
import app.tandemforactual.ui.core.ui.TagNotesField
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.RowProblem
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.route_choose_payee
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.transactions_add_note
import app.tandemforactual.ui.generated.resources.transactions_choice_gone
import app.tandemforactual.ui.generated.resources.transactions_choose_account
import app.tandemforactual.ui.generated.resources.transactions_choose_destination_account
import app.tandemforactual.ui.generated.resources.transactions_choose_source_account
import app.tandemforactual.ui.generated.resources.transactions_transfer_from
import app.tandemforactual.ui.generated.resources.transactions_transfer_to
import com.composables.icons.lucide.ArrowDownLeft
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Scrolls notes into view while they are focused, and hides the software keyboard while the keypad shows. */
@Composable
internal fun TransactionFormKeyboardHandling(
    notesFocused: Boolean,
    keypadVisible: Boolean,
) {
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val routeScrollState = LocalRouteScrollState.current
    LaunchedEffect(notesFocused) {
        if (notesFocused) {
            routeScrollState?.let { scroll -> snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
        }
    }
    LaunchedEffect(keypadVisible) {
        if (keypadVisible) {
            softwareKeyboard?.hide()
        }
    }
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
                .focusProperties { canFocus = false }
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

/** The payee, category, account and date rows, or a transfer's accounts and any category it has. */
@Composable
internal fun TransactionFormDetailsCard(
    state: AppState,
    navigation: AppNavigation,
    pickers: TransactionFormPickerState,
    showCategory: Boolean,
    onDismissKeypad: () -> Unit,
    category: TransactionCategoryField? = null,
) {
    SectionCard(title = "") {
        if (state.transactionType == TRANSFER) {
            TransferAccountRows(
                state,
                onChooseSource = {
                    onDismissKeypad()
                    pickers.showAccountPicker = true
                },
                onChooseDestination = {
                    onDismissKeypad()
                    navigation.open(AppRoute.CHOOSE_PAYEE)
                },
            )
            if (showCategory) TransactionCategoryRow(state, navigation, category, onDismissKeypad)
        } else {
            TransactionPickerRow(state.transactionPayee, stringResource(Res.string.route_choose_payee), ConceptIcons.payee) {
                onDismissKeypad()
                navigation.open(AppRoute.CHOOSE_PAYEE)
            }
            if (showCategory) TransactionCategoryRow(state, navigation, category, onDismissKeypad)
            DividerLine()
            TransactionPickerRow(
                state.transactionAccount,
                stringResource(Res.string.transactions_choose_account),
                ConceptIcons.account,
                // Only a rejected entry's gone account leaves a form that is replacing it without one.
                problem = goneChoiceProblem(state.replacesOperationId.isNotEmpty() && state.newTransactionAccountId.isBlank()),
            ) {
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
        val step: (String) -> Unit = { state.transactionDate = it }
        val steppers: @Composable RowScope.() -> Unit = { DayStepButtons(state.transactionDate, onDateChange = step) }
        Column {
            TransactionPickerRow(
                displayTransactionDate(state.transactionDate),
                stringResource(Res.string.date_picker_choose_date),
                Lucide.CalendarDays,
                trailing = if (inline) steppers else null,
                onClick = onClick,
            )
            if (!inline) {
                DayStepButtons(
                    state.transactionDate,
                    Modifier.align(Alignment.End).padding(end = TandemSpacing.large, bottom = TandemSpacing.small),
                    inRow = false,
                    onDateChange = step,
                )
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

/**
 * The transaction's tools side by side under the amount, centred on every line: split, and on a new transaction, receipt
 * scanning and Save as template.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionToolsRow(content: @Composable RowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        content = content,
    )
}

/**
 * Whether the transfer being edited is the receiving side of its pair: the money came into this transaction's account, so
 * the other account is the one it came from.
 */
internal val AppState.editsReceivingTransfer: Boolean
    get() = transactionType == TRANSFER && selectedTransactionIsTransfer && (selectedTransactionAmountMinor ?: 0L) > 0L

/**
 * A transfer's account rows, labelled From and To once chosen, each with its own direction icon. A transaction is stored
 * under its own account, so the receiving side shows the other account as From and its own as To.
 */
@Composable
internal fun TransferAccountRows(
    state: AppState,
    onChooseSource: () -> Unit,
    onChooseDestination: () -> Unit,
) {
    val receiving = state.editsReceivingTransfer
    TransactionPickerRow(
        if (receiving) state.transactionPayee else state.transactionAccount,
        stringResource(Res.string.transactions_choose_source_account),
        Lucide.ArrowUpRight,
        label = stringResource(Res.string.transactions_transfer_from),
        onClick = if (receiving) onChooseDestination else onChooseSource,
    )
    DividerLine()
    TransactionPickerRow(
        if (receiving) state.transactionAccount else state.transactionPayee,
        stringResource(Res.string.transactions_choose_destination_account),
        Lucide.ArrowDownLeft,
        label = stringResource(Res.string.transactions_transfer_to),
        onClick = if (receiving) onChooseSource else onChooseDestination,
    )
}

/** Marks a row left empty because what a rejected entry chose there no longer exists. */
@Composable
internal fun goneChoiceProblem(gone: Boolean): RowProblem = RowProblem(stringResource(Res.string.transactions_choice_gone).takeIf { gone })
