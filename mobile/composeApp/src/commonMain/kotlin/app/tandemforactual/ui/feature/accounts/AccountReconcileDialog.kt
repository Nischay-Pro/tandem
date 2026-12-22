@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.ui.core.AFTER_AMOUNT_SYMBOL_POSITION
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.activityTransactionLeading
import app.tandemforactual.ui.core.ui.transactionRowSubtitle
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.HapticWhenReached
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.lazySectionCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.CheckBoxMark
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_reconcile
import app.tandemforactual.ui.generated.resources.accounts_reconcile_cleared_balance
import app.tandemforactual.ui.generated.resources.accounts_reconcile_difference
import app.tandemforactual.ui.generated.resources.accounts_reconcile_enter_balance
import app.tandemforactual.ui.generated.resources.accounts_reconcile_load_older
import app.tandemforactual.ui.generated.resources.accounts_reconcile_mark
import app.tandemforactual.ui.generated.resources.accounts_reconcile_select_items
import app.tandemforactual.ui.generated.resources.accounts_reconcile_statement_balance
import app.tandemforactual.ui.generated.resources.accounts_reconcile_transactions
import app.tandemforactual.ui.generated.resources.accounts_reconcile_working
import app.tandemforactual.ui.generated.resources.bank_loading
import app.tandemforactual.ui.generated.resources.reconcile_difference_matched
import app.tandemforactual.ui.generated.resources.reconcile_difference_unmatched
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_negative
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_positive
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Diff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountReconcileDialog(
    state: AppState,
    accountName: String,
    accountCurrency: String? = null,
    clearedBalanceMinor: Long?,
    transactions: List<TransactionItem>,
    hasMoreTransactions: Boolean,
    loadingMoreTransactions: Boolean,
    onLoadMoreTransactions: () -> Unit,
    selectedIds: Set<String>,
    statementBalance: String,
    busy: Boolean,
    message: String?,
    onStatementBalanceChange: (String) -> Unit,
    onSelectedChange: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (differenceMinor: Long, onSuccess: () -> Unit) -> Unit,
) {
    val statementMinor = state.parseAmountMinorUnits(statementBalance)
    val projectedClearedBalance =
        clearedBalanceMinor?.let { reconciliationClearedBalanceMinor(it, transactions, selectedIds) }
    val differenceMinor = reconciliationDifferenceMinor(statementMinor, projectedClearedBalance)
    var sheetVisible by remember { mutableStateOf(true) }
    var confirmingAdjustment by remember { mutableStateOf(false) }
    val listTitle = stringResource(Res.string.accounts_reconcile_transactions)
    val listDetail = stringResource(Res.string.accounts_reconcile_select_items)
    val requestDismiss = { if (!busy) sheetVisible = false }
    val loadMore: @Composable () -> Unit = { ReconcileLoadMore(busy, loadingMoreTransactions, onLoadMoreTransactions) }
    TandemTaskSheet(
        visible = sheetVisible,
        onDismissRequest = requestDismiss,
        onDismissed = onDismiss,
    ) {
        SurfaceCard(Modifier.fillMaxSize().clearsFocusOnTap()) {
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = TandemSpacing.large),
                ) {
                    item(key = "reconcile-intro") {
                        ReconcileIntro(
                            state = state,
                            accountName = accountName,
                            accountCurrency = accountCurrency,
                            statementBalance = statementBalance,
                            missingStatement = statementMinor == null,
                            busy = busy,
                            onStatementBalanceChange = onStatementBalanceChange,
                            onClose = requestDismiss,
                        )
                    }
                    reconcileTransactions(
                        title = listTitle,
                        detail = listDetail,
                        transactions = transactions,
                        loadMore = loadMore.takeIf { hasMoreTransactions },
                    ) { transaction ->
                        ReconcileTransactionRow(state, accountCurrency, transaction, selectedIds, !busy, onSelectedChange)
                    }
                }
                DividerLine()
                ReconcileBalanceSummary(state, accountCurrency, projectedClearedBalance, differenceMinor)
                message?.let { InlineMessage(it, InlineMessageKind.ERROR, Modifier.padding(horizontal = TandemSpacing.large)) }
                ReconcileActions(busy, canFinishReconciliation(statementMinor, differenceMinor, busy), requestDismiss) {
                    if (differenceMinor == 0L) onConfirm(0L, requestDismiss) else confirmingAdjustment = true
                }
            }
        }
    }
    if (statementMinor != null && differenceMinor != null) {
        val question = reconcileAdjustmentMessage(state, accountCurrency, statementMinor, differenceMinor)
        ReconcileAdjustmentDialog(confirmingAdjustment && differenceMinor != 0L, question, { confirmingAdjustment = false }) {
            confirmingAdjustment = false
            onConfirm(differenceMinor, requestDismiss)
        }
    }
}

/** The transactions to tick, left out when every one is already reconciled. */
private fun LazyListScope.reconcileTransactions(
    title: String,
    detail: String,
    transactions: List<TransactionItem>,
    loadMore: (@Composable () -> Unit)?,
    row: @Composable (TransactionItem) -> Unit,
) {
    val rows = transactions.filter { it.recordId != null }
    if (rows.isEmpty() && loadMore == null) return
    lazySectionCard(
        keyPrefix = "reconcile",
        title = title,
        detail = detail,
        rows = rows,
        rowKey = { it.recordId.orEmpty() },
        footer = loadMore,
        row = row,
    )
}

/** The title, account and statement balance field. */
@Composable
private fun ReconcileIntro(
    state: AppState,
    accountName: String,
    accountCurrency: String?,
    statementBalance: String,
    missingStatement: Boolean,
    busy: Boolean,
    onStatementBalanceChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large).padding(bottom = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        TandemModalHeader(
            title = stringResource(Res.string.accounts_reconcile),
            onClose = onClose,
            enabled = !busy,
            leadingIcon = Lucide.Check,
        )
        BodyText(accountName)
        StatementBalanceField(state, accountCurrency, statementBalance, busy, onStatementBalanceChange)
        if (missingStatement) {
            InlineMessage(stringResource(Res.string.accounts_reconcile_enter_balance), InlineMessageKind.INFO)
        }
    }
}

/** The statement balance with a sign switch, since some number pads have no minus key. */
@Composable
private fun StatementBalanceField(
    state: AppState,
    accountCurrency: String?,
    statementBalance: String,
    busy: Boolean,
    onStatementBalanceChange: (String) -> Unit,
) {
    val currencySettings = state.budgetDisplaySettings
    val usesBudgetCurrency = accountCurrency == null || accountCurrency == state.budgetCurrencyCode
    val negative = statementBalanceIsNegative(statementBalance)
    val focusManager = LocalFocusManager.current
    val haptics = rememberTandemHaptics()
    val palette = tandemPalette
    val signLabel =
        stringResource(if (negative) Res.string.reconcile_sign_make_positive else Res.string.reconcile_sign_make_negative)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Box(Modifier.weight(1f)) {
            TextFieldCard(
                stringResource(Res.string.accounts_reconcile_statement_balance),
                statementBalance,
                onStatementBalanceChange,
                TextFieldOptions(
                    placeholder = state.formatAccountMoney(0, accountCurrency),
                    currencySymbol = currencySettings?.currencySymbol?.takeIf { usesBudgetCurrency && it.isNotBlank() },
                    currencySymbolAfter = currencySettings?.currencySymbolPosition == AFTER_AMOUNT_SYMBOL_POSITION,
                    currencySymbolSpace = currencySettings?.currencySpaceBetweenAmountAndSymbol == true,
                    amountFractionDigits = currencySettings?.currencyFractionDigits ?: 2,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    onFocusedChange = { focused ->
                        if (!focused) onStatementBalanceChange(state.formattedStatementBalance(statementBalance))
                    },
                ),
            )
        }
        TandemIconButton(
            Lucide.Diff,
            signLabel,
            sizeDp = 52,
            iconSizeDp = 20,
            enabled = !busy,
            tint = if (negative) palette.negative else palette.text,
            containerColor = if (negative) palette.negative.copy(alpha = SIGN_WASH) else palette.surface,
            shape = RoundedCornerShape(TandemShapes.medium),
            borderColor = if (negative) palette.negative else palette.outline,
        ) {
            focusManager.clearFocus()
            haptics.perform(HapticEvent.SELECTION)
            onStatementBalanceChange(toggleStatementBalanceSign(state.formattedStatementBalance(statementBalance)))
        }
    }
    ClearFocusWhenKeyboardHides()
}

/** Leaves the focused field when the keyboard closes, since closing it with Back keeps the focus. */
@Composable
private fun ClearFocusWhenKeyboardHides() {
    val focusManager = LocalFocusManager.current
    val keyboardShown = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var keyboardWasShown by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardShown) {
        if (keyboardWasShown && !keyboardShown) focusManager.clearFocus()
        keyboardWasShown = keyboardShown
    }
}

/** A tap on the sheet outside any control leaves the focused field. */
@Composable
private fun Modifier.clearsFocusOnTap(): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }
}

/** The projected cleared balance and how far it is from the statement, pinned above the actions. */
@Composable
private fun ReconcileBalanceSummary(
    state: AppState,
    accountCurrency: String?,
    projectedClearedBalance: Long?,
    differenceMinor: Long?,
) {
    val balanceMatches = differenceMinor == 0L
    HapticWhenReached(balanceMatches)
    val palette = tandemPalette
    Column(Modifier.padding(vertical = TandemSpacing.extraSmall)) {
        ListRow(
            stringResource(Res.string.accounts_reconcile_cleared_balance),
            trailing =
                projectedClearedBalance?.let { state.maskedAccountMoney(it, accountCurrency) }
                    ?: stringResource(Res.string.sync_value_unavailable),
            leading = RowLeading.Icon(Lucide.Scale),
            options = ListRowOptions(dense = true, animateChanges = true),
        )
        ListRow(
            stringResource(Res.string.accounts_reconcile_difference),
            subtitle =
                stringResource(differenceMinor?.let { differenceStatus(balanceMatches) } ?: Res.string.accounts_reconcile_enter_balance),
            trailing = differenceMinor?.let { state.maskedAccountMoney(it, accountCurrency) },
            leading =
                if (balanceMatches) {
                    RowLeading.Icon(Lucide.CircleCheck, palette.positive)
                } else {
                    RowLeading.Icon(Lucide.CircleDashed, palette.warning.takeIf { differenceMinor != null })
                },
            options =
                ListRowOptions(
                    trailingColor = if (balanceMatches) palette.positive else palette.warning,
                    dense = true,
                    animateChanges = true,
                ),
        )
    }
}

private fun differenceStatus(balanceMatches: Boolean) =
    if (balanceMatches) Res.string.reconcile_difference_matched else Res.string.reconcile_difference_unmatched

/** One transaction to tick off, labelled as Activity labels it, with its amount and tick box. */
@Composable
private fun ReconcileTransactionRow(
    state: AppState,
    accountCurrency: String?,
    transaction: TransactionItem,
    selectedIds: Set<String>,
    enabled: Boolean,
    onSelectedChange: (String, Boolean) -> Unit,
) {
    val id = transaction.recordId.orEmpty()
    val checked = id in selectedIds
    val haptics = rememberTandemHaptics()
    val focusManager = LocalFocusManager.current
    ListRow(
        transaction.payee,
        transactionRowSubtitle(transaction, showDate = true),
        leading = activityTransactionLeading(transaction),
        options = ListRowOptions(dense = true, showChevron = false),
        modifier =
            Modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox) {
                focusManager.clearFocus()
                haptics.perform(HapticEvent.SELECTION)
                onSelectedChange(id, it)
            },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                PrivacyAmountText(
                    state.maskedAccountMoney(transaction.amountMinorUnits, accountCurrency),
                    privacyModeEnabled = false,
                    color = amountColor(transaction.amountMinorUnits > 0),
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                )
                CheckBoxMark(checked, enabled)
            }
        },
    )
}

/** Loads the next page of older transactions. */
@Composable
private fun ReconcileLoadMore(
    busy: Boolean,
    loading: Boolean,
    onLoadMore: () -> Unit,
) {
    SectionCardBody {
        TandemActionButton(
            stringResource(if (loading) Res.string.bank_loading else Res.string.accounts_reconcile_load_older),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !busy && !loading,
            loading = loading,
            onClick = onLoadMore,
        )
    }
}

/** The cancel and mark reconciled buttons. */
@Composable
private fun ReconcileActions(
    busy: Boolean,
    canFinish: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemActionButton(
            stringResource(Res.string.accounts_cancel),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            enabled = !busy,
            onClick = onCancel,
        )
        TandemActionButton(
            stringResource(if (busy) Res.string.accounts_reconcile_working else Res.string.accounts_reconcile_mark),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Check,
            enabled = canFinish,
            loading = busy,
            onClick = onConfirm,
        )
    }
}

private const val SIGN_WASH = 0.14f
