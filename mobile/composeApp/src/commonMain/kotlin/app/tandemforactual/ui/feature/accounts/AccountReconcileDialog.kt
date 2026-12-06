@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.HapticWhenReached
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.CheckBoxRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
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
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.reconcile_difference_matched
import app.tandemforactual.ui.generated.resources.reconcile_difference_unmatched
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_negative
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_positive
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountReconcileDialog(
    state: AppState,
    accountName: String,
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
    onConfirm: (onSuccess: () -> Unit) -> Unit,
) {
    val statementMinor = state.parseAmountMinorUnits(statementBalance)
    val projectedClearedBalance =
        clearedBalanceMinor?.let { reconciliationClearedBalanceMinor(it, transactions, selectedIds) }
    val differenceMinor =
        if (statementMinor != null && projectedClearedBalance != null) {
            statementMinor - projectedClearedBalance
        } else {
            null
        }
    val canFinish = canFinishReconciliation(statementMinor, differenceMinor, busy)
    var sheetVisible by remember { mutableStateOf(true) }
    val requestDismiss = { if (!busy) sheetVisible = false }
    TandemTaskSheet(
        visible = sheetVisible,
        onDismissRequest = requestDismiss,
        onDismissed = onDismiss,
    ) {
        SurfaceCard(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = TandemSpacing.large),
                ) {
                    item(key = "reconcile-intro") {
                        ReconcileIntro(
                            state = state,
                            accountName = accountName,
                            statementBalance = statementBalance,
                            missingStatement = statementMinor == null,
                            busy = busy,
                            onStatementBalanceChange = onStatementBalanceChange,
                            onClose = requestDismiss,
                        )
                    }
                    reconcileTransactionItems(
                        state = state,
                        transactions = transactions,
                        selectedIds = selectedIds,
                        busy = busy,
                        onSelectedChange = onSelectedChange,
                    )
                    if (hasMoreTransactions) {
                        item(key = "reconcile-load-more") {
                            ReconcileLoadMore(busy, loadingMoreTransactions, onLoadMoreTransactions)
                        }
                    }
                }
                DividerLine()
                ReconcileBalanceSummary(state, projectedClearedBalance, differenceMinor)
                message?.let { InlineMessage(it, InlineMessageKind.INFO, Modifier.padding(horizontal = TandemSpacing.large)) }
                ReconcileActions(busy, canFinish, requestDismiss) { onConfirm(requestDismiss) }
            }
        }
    }
}

/** The title, account, statement balance field and the heading of the transaction list. */
@Composable
private fun ReconcileIntro(
    state: AppState,
    accountName: String,
    statementBalance: String,
    missingStatement: Boolean,
    busy: Boolean,
    onStatementBalanceChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large).padding(bottom = TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        ReconcileHeader(busy, onClose)
        BodyText(accountName)
        StatementBalanceField(state, statementBalance, busy, onStatementBalanceChange)
        if (missingStatement) {
            InlineMessage(stringResource(Res.string.accounts_reconcile_enter_balance), InlineMessageKind.INFO)
        }
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(
                stringResource(Res.string.accounts_reconcile_transactions),
                modifier = Modifier.semantics { heading() },
                color = tandemPalette.text,
                style = TandemTextStyles.title,
            )
            Text(stringResource(Res.string.accounts_reconcile_select_items), color = tandemPalette.muted, style = TandemTextStyles.caption)
        }
    }
}

/** The statement balance with a sign switch, since some number pads have no minus key. */
@Composable
private fun StatementBalanceField(
    state: AppState,
    statementBalance: String,
    busy: Boolean,
    onStatementBalanceChange: (String) -> Unit,
) {
    val currencySettings = state.budgetDisplaySettings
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
                    placeholder = state.formatCurrency(0),
                    currencySymbol = currencySettings?.currencySymbol?.takeIf { it.isNotBlank() },
                    currencySymbolAfter = currencySettings?.currencySymbolPosition == "after",
                    currencySymbolSpace = currencySettings?.currencySpaceBetweenAmountAndSymbol == true,
                    amountFractionDigits = currencySettings?.currencyFractionDigits ?: 2,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                ),
            )
        }
        TandemIconButton(
            if (negative) Lucide.Minus else Lucide.Plus,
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
            onStatementBalanceChange(toggleStatementBalanceSign(statementBalance))
        }
    }
}

/** The reconcile title and close button. */
@Composable
private fun ReconcileHeader(
    busy: Boolean,
    onClose: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(Lucide.Check, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.accent)
        Text(
            stringResource(Res.string.accounts_reconcile),
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TandemIconButton(
            Lucide.X,
            stringResource(Res.string.common_close),
            sizeDp = 40,
            iconSizeDp = 18,
            enabled = !busy,
            onClick = onClose,
        )
    }
}

/** The projected cleared balance and how far it is from the statement, pinned above the actions. */
@Composable
private fun ReconcileBalanceSummary(
    state: AppState,
    projectedClearedBalance: Long?,
    differenceMinor: Long?,
) {
    val balanceMatches = differenceMinor == 0L
    HapticWhenReached(balanceMatches)
    val palette = tandemPalette
    Column(Modifier.padding(vertical = TandemSpacing.extraSmall)) {
        ListRow(
            stringResource(Res.string.accounts_reconcile_cleared_balance),
            trailing = projectedClearedBalance?.let(state::maskedCurrency) ?: stringResource(Res.string.sync_value_unavailable),
            leading = RowLeading.Icon(Lucide.Scale),
            options = ListRowOptions(dense = true, animateChanges = true),
        )
        ListRow(
            stringResource(Res.string.accounts_reconcile_difference),
            subtitle = differenceMinor?.let { stringResource(differenceStatus(balanceMatches)) },
            trailing = differenceMinor?.let(state::maskedCurrency) ?: "—",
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

/** The transactions to tick off against the statement. */
private fun LazyListScope.reconcileTransactionItems(
    state: AppState,
    transactions: List<TransactionItem>,
    selectedIds: Set<String>,
    busy: Boolean,
    onSelectedChange: (String, Boolean) -> Unit,
) {
    val rows = transactions.filter { it.recordId != null }
    itemsIndexed(rows, key = { _, transaction -> "reconcile:${transaction.recordId}" }) { index, transaction ->
        val id = transaction.recordId.orEmpty()
        Column {
            if (index > 0) DividerLine()
            CheckBoxRow(
                transaction.payee,
                "${transaction.dateLabel} · ${state.maskedCurrency(transaction.amountMinorUnits)}",
                checked = id in selectedIds,
                enabled = !busy,
                onChange = { onSelectedChange(id, it) },
            )
        }
    }
}

/** Loads the next page of older transactions. */
@Composable
private fun ReconcileLoadMore(
    busy: Boolean,
    loading: Boolean,
    onLoadMore: () -> Unit,
) {
    Column {
        DividerLine()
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
