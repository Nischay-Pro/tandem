@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.activityTransactionLeading
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.transactionRowSubtitle
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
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
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.KeypadBesideWhenShort
import app.tandemforactual.ui.design.templates.LocalKeypadBeside
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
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
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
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
    onAsk: (open: () -> Unit) -> Unit = { it() },
) {
    val statementMinor = statementBalance.toHundredths()
    val projectedClearedBalance =
        clearedBalanceMinor?.let { reconciliationClearedBalanceMinor(it, transactions, selectedIds) }
    val differenceMinor = reconciliationDifferenceMinor(statementMinor, projectedClearedBalance)
    var sheetVisible by remember { mutableStateOf(true) }
    val asking = remember { mutableStateOf(false) }
    val requestDismiss = { if (!busy) sheetVisible = false }
    val loadMore: @Composable () -> Unit = { ReconcileLoadMore(busy, loadingMoreTransactions, onLoadMoreTransactions) }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(
            visible = sheetVisible,
            onDismissRequest = requestDismiss,
            onDismissed = onDismiss,
        ) {
            val footer: @Composable ColumnScope.() -> Unit = {
                NumberKeypadSlot()
                ReconcileFooter(
                    state,
                    accountCurrency,
                    projectedClearedBalance,
                    differenceMinor,
                    message,
                    busy,
                    canFinishReconciliation(statementMinor, differenceMinor, busy),
                    keypad.activeId == null,
                    requestDismiss,
                ) {
                    when {
                        !sheetVisible || !keypad.commit() -> Unit
                        differenceMinor == 0L -> onConfirm(0L, requestDismiss)
                        else -> onAsk { asking.value = true }
                    }
                }
            }
            KeypadBesideWhenShort(Modifier.fillMaxSize(), side = footer) {
                SurfaceCard(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        ReconcileList(
                            Modifier.weight(1f),
                            ReconcileListContent(state, accountName, accountCurrency, transactions, selectedIds),
                            ReconcileStatement(statementBalance, busy, onStatementBalanceChange, requestDismiss),
                            loadMore.takeIf { hasMoreTransactions },
                            onSelectedChange,
                        )
                        if (!LocalKeypadBeside.current) footer()
                    }
                }
            }
        }
    }
    ReconcileAdjustmentQuestion(state, accountCurrency, statementMinor, differenceMinor, asking) { onConfirm(it, requestDismiss) }
}

private class ReconcileListContent(
    val state: AppState,
    val accountName: String,
    val accountCurrency: String?,
    val transactions: List<TransactionItem>,
    val selectedIds: Set<String>,
)

private class ReconcileStatement(
    val balance: String,
    val busy: Boolean,
    val onChange: (String) -> Unit,
    val onClose: () -> Unit,
)

/** The statement balance on top and the transactions to tick below it. */
@Composable
private fun ReconcileList(
    modifier: Modifier,
    content: ReconcileListContent,
    statement: ReconcileStatement,
    loadMore: (@Composable () -> Unit)?,
    onSelectedChange: (String, Boolean) -> Unit,
) {
    val listTitle = stringResource(Res.string.accounts_reconcile_transactions)
    val listDetail = stringResource(Res.string.accounts_reconcile_select_items)
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = TandemSpacing.large)) {
        item(key = "reconcile-intro") {
            ReconcileIntro(
                state = content.state,
                accountName = content.accountName,
                accountCurrency = content.accountCurrency,
                statementBalance = statement.balance,
                missingStatement = statement.balance.toHundredths() == null,
                busy = statement.busy,
                onStatementBalanceChange = statement.onChange,
                onClose = statement.onClose,
            )
        }
        reconcileTransactions(listTitle, listDetail, content.transactions, loadMore) { transaction ->
            ReconcileTransactionRow(
                content.state,
                content.accountCurrency,
                transaction,
                content.selectedIds,
                !statement.busy,
                onSelectedChange,
            )
        }
    }
}

/** The balances, any message and the buttons under the list. */
@Composable
private fun ReconcileFooter(
    state: AppState,
    accountCurrency: String?,
    projectedClearedBalance: Long?,
    differenceMinor: Long?,
    message: String?,
    busy: Boolean,
    canFinish: Boolean,
    showBalances: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    DividerLine()
    if (showBalances) ReconcileBalanceSummary(state, accountCurrency, projectedClearedBalance, differenceMinor)
    message?.let { InlineMessage(it, InlineMessageKind.ERROR, Modifier.padding(horizontal = TandemSpacing.large)) }
    ReconcileActions(busy, canFinish, onCancel, onConfirm)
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
        )
        BodyText(maskedName(accountName))
        StatementBalanceField(state, accountCurrency, statementBalance, onStatementBalanceChange)
        if (missingStatement) {
            InlineMessage(stringResource(Res.string.accounts_reconcile_enter_balance), InlineMessageKind.INFO)
        }
    }
}

/** The statement balance, typed with the keypad's sign key for a balance owed. */
@Composable
private fun StatementBalanceField(
    state: AppState,
    accountCurrency: String?,
    statementBalance: String,
    onStatementBalanceChange: (String) -> Unit,
) {
    FormNumberField(
        "reconcile.statement",
        stringResource(Res.string.accounts_reconcile_statement_balance),
        budgetMoneySpec(
            state.budgetDisplaySettings,
            negative = true,
            withSymbol =
                accountCurrency == null || accountCurrency == state.budgetCurrencyCode,
        ),
        statementBalance.ifEmpty { null },
        { onStatementBalanceChange(it.orEmpty()) },
        placeholder = state.formatAccountMoney(0, accountCurrency),
    )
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
        maskedName(transaction.payee),
        maskedName(transactionRowSubtitle(transaction, showDate = true)),
        leading = activityTransactionLeading(transaction, LocalMaskNames.current),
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
