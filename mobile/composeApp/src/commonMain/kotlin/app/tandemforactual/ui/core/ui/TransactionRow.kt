@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.notesWithForeignAmountHidden
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.formatSignedCurrency
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowDivider
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.ListSectionHeader
import app.tandemforactual.ui.design.rows.RowContextMenu
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.RowMenuAction
import app.tandemforactual.ui.design.rows.SwipeToDeleteBox
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.swipe_delete
import app.tandemforactual.ui.generated.resources.sync_open_label
import app.tandemforactual.ui.generated.resources.transaction_row_amount_income
import app.tandemforactual.ui.generated.resources.transaction_row_amount_none
import app.tandemforactual.ui.generated.resources.transaction_row_amount_spending
import app.tandemforactual.ui.generated.resources.transaction_row_has_receipt
import app.tandemforactual.ui.generated.resources.transaction_row_select
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareCheck
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionRow(
    transaction: TransactionItem,
    privacyModeEnabled: Boolean,
    activityStyle: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    showDateHeader: Boolean = true,
    showAccount: Boolean = false,
    showDivider: Boolean = false,
    syncStatus: String? = null,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onSwipeDelete: (() -> Unit)? = null,
    swipeDeleteHeld: Boolean = false,
    highlighted: Boolean = false,
    selectionMenuActions: List<RowMenuAction> = emptyList(),
    runningBalance: String? = null,
    showDateInRow: Boolean = false,
    onClick: () -> Unit,
) {
    val amountText = formatSignedCurrency(transaction.amountMinorUnits, transaction.displaySettings)
    val hasReceipt = transaction.recordId?.let { it in LocalReceiptPhotoKeys.current } == true
    Column(modifier) {
        if (showDateHeader) ListSectionHeader(transaction.dateLabel)
        val row: @Composable (Modifier) -> Unit = { rowModifier ->
            TransactionRowContent(
                transaction,
                amountText,
                privacyModeEnabled,
                activityStyle,
                selectionMode,
                selected,
                showAccount,
                TrailingExtras(syncStatus, runningBalance, hasReceipt, showDateInRow),
                highlighted,
                onLongClick,
                onClick,
                rowModifier,
            )
        }
        RowContextMenu(transactionRowMenuActions(selectionMode, onClick, onLongClick, onSwipeDelete, selectionMenuActions)) {
            if (onSwipeDelete != null) SwipeToDeleteBox(onSwipeDelete, held = swipeDeleteHeld, content = row) else row(Modifier)
        }
        if (showDivider) ListRowDivider()
    }
}

/**
 * Open, select and delete: what a tap, long-press and swipe do, for a right-click, plus [selectionActions] for the
 * whole selection while selecting. Rows with only a tap get no menu.
 */
@Composable
internal fun transactionRowMenuActions(
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onSelect: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    selectionActions: List<RowMenuAction> = emptyList(),
): List<RowMenuAction> {
    val open = stringResource(Res.string.sync_open_label)
    val select = stringResource(Res.string.transaction_row_select)
    val delete = stringResource(Res.string.swipe_delete)
    return remember(selectionMode, onOpen, onSelect, onDelete, selectionActions, open, select, delete) {
        if (onSelect == null && onDelete == null) return@remember emptyList()
        listOfNotNull(
            RowMenuAction(open, Lucide.ExternalLink, onClick = onOpen),
            onSelect?.takeUnless { selectionMode }?.let { RowMenuAction(select, Lucide.SquareCheck, onClick = it) },
            onDelete?.let { RowMenuAction(delete, Lucide.Trash2, destructive = true, onClick = it) },
        ) + selectionActions.takeIf { selectionMode }.orEmpty()
    }
}

/** The highlighted list row for one transaction, without its date header and divider. */
@Composable
private fun TransactionRowContent(
    transaction: TransactionItem,
    amountText: String,
    privacyModeEnabled: Boolean,
    activityStyle: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    showAccount: Boolean,
    extras: TrailingExtras,
    highlighted: Boolean,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val palette = tandemPalette
    val subtitle = transactionRowSubtitle(transaction, showAccount, extras.showDate)
    val secondaryLabel = if (privacyModeEnabled) notesWithForeignAmountHidden(subtitle, HIDDEN_AMOUNT) else subtitle
    val customTrailing =
        activityStyle || extras.syncStatus != null || extras.runningBalance != null || privacyModeEnabled || extras.hasReceipt
    Box(
        Modifier
            .padding(horizontal = if (highlighted) TandemSpacing.extraSmall else 0.dp)
            .clip(RoundedCornerShape(TandemShapes.control))
            .background(if (highlighted) palette.accentSurface else Color.Transparent),
    ) {
        ListRow(
            maskedName(transaction.payee),
            maskedSubtitle(secondaryLabel, transaction, extras.showDate),
            amountText.takeUnless { customTrailing },
            leading = transactionRowLeading(transaction, activityStyle, selectionMode, selected),
            options =
                ListRowOptions(
                    trailingColor = amountColor(transaction.amountMinorUnits > 0),
                    trailingDescription = stringResource(activityAmountAccessibilityDescription(transaction.amountMinorUnits), amountText),
                ),
            modifier = if (selectionMode) modifier.semantics { this.selected = selected } else modifier,
            onClick = onClick,
            onLongClick = onLongClick,
            trailingContent =
                if (customTrailing) {
                    { TransactionRowTrailing(transaction, privacyModeEnabled, extras) }
                } else {
                    null
                },
        )
    }
}

@Composable
private fun transactionRowLeading(
    transaction: TransactionItem,
    activityStyle: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
): RowLeading =
    when {
        selectionMode -> RowLeading.Icon(if (selected) Lucide.Check else Lucide.Square, showsSelection = true)
        activityStyle -> activityTransactionLeading(transaction, LocalMaskNames.current)
        transaction.isTransfer -> RowLeading.Account(maskedName(transaction.payee), fallback = Lucide.ArrowLeftRight)
        LocalMaskNames.current -> RowLeading.Icon(transaction.categoryIcon ?: Lucide.Receipt)
        else -> RowLeading.Merchant(transaction.merchantIcon, fallback = transaction.categoryIcon ?: Lucide.Receipt)
    }

/**
 * What can sit by a row's amount: its sync state, the account's balance after it and whether it has a receipt photo; and
 * whether the row shows its own date because no date header groups it.
 */
private data class TrailingExtras(
    val syncStatus: String?,
    val runningBalance: String?,
    val hasReceipt: Boolean,
    val showDate: Boolean,
)

/** The amount, the balance after it and the sync chip shown at the end of an activity-style transaction row. */
@Composable
private fun TransactionRowTrailing(
    transaction: TransactionItem,
    privacyModeEnabled: Boolean,
    extras: TrailingExtras,
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            if (extras.hasReceipt) {
                Icon(
                    Lucide.ReceiptText,
                    contentDescription = stringResource(Res.string.transaction_row_has_receipt),
                    modifier = Modifier.size(TandemIconSize.small),
                    tint = tandemPalette.muted,
                )
            }
            TransactionAmount(
                transaction,
                privacyModeEnabled = privacyModeEnabled,
                fractionDigits =
                    transaction.displaySettings
                        ?.takeUnless { it.hideFraction }
                        ?.currencyFractionDigits ?: 0,
            )
        }
        extras.runningBalance?.takeUnless { privacyModeEnabled }?.let {
            Text(it, color = tandemPalette.muted, fontSize = TandemTypography.micro, style = tabularTextStyle)
        }
        extras.syncStatus?.let { TransactionSyncChip(it) }
    }
}

internal fun activityTransactionSubtitle(
    transaction: TransactionItem,
    showAccount: Boolean,
    transferLabel: String,
    showDate: Boolean = false,
    hideNote: Boolean = false,
): String {
    val note = transaction.notes.trim().let { if (hideNote && it.isNotEmpty()) MASKED_NAME else it }
    val betweenBudgetAccounts = transaction.isTransfer && !transaction.takesCategory
    val category = transactionCategoryLabel(transaction.category, transaction.categoryId, betweenBudgetAccounts, transferLabel)
    return listOfNotNull(
        transaction.dateLabel.takeIf { showDate && it.isNotBlank() },
        note.takeIf(String::isNotEmpty),
        category.takeIf(String::isNotBlank),
        transaction.account.takeIf { showAccount && it.isNotBlank() },
    ).joinToString(" · ")
}

internal fun activityTransactionLeading(
    transaction: TransactionItem,
    maskNames: Boolean = false,
): RowLeading =
    if (transaction.isTransfer) {
        RowLeading.Account(transaction.payee, fallback = Lucide.ArrowLeftRight)
    } else {
        payeeLeading(
            transaction.icon.ifBlank { transaction.payee },
            transaction.merchantIcon,
            transaction.categoryIcon ?: Lucide.Receipt,
            maskNames,
        )
    }

internal fun activityAmountAccessibilityDescription(amountMinorUnits: Long): StringResource =
    when {
        amountMinorUnits > 0 -> Res.string.transaction_row_amount_income
        amountMinorUnits < 0 -> Res.string.transaction_row_amount_spending
        else -> Res.string.transaction_row_amount_none
    }

internal fun activityAmountFractionRange(
    value: String,
    fractionDigits: Int,
): IntRange? = amountAnnotatedString(value, fractionDigits).spanStyles.lastOrNull()?.let { it.start until it.end }

internal fun activityAmountAnnotatedString(
    value: String,
    fractionDigits: Int,
): AnnotatedString = amountAnnotatedString(value, fractionDigits)

/** [transaction]'s amount as Activity shows it: signed, with small cents, in the income colour when money comes in. */
@Composable
internal fun TransactionAmount(
    transaction: TransactionItem,
    privacyModeEnabled: Boolean,
    fractionDigits: Int,
) {
    val value = formatSignedCurrency(transaction.amountMinorUnits, transaction.displaySettings)
    val amountMinorUnits = transaction.amountMinorUnits
    val color = amountColor(amountMinorUnits > 0)
    if (privacyModeEnabled) {
        PrivacyAmountText(
            value,
            privacyModeEnabled = true,
            color = color,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            fractionDigits = fractionDigits,
        )
        return
    }
    val description = stringResource(activityAmountAccessibilityDescription(amountMinorUnits), value)
    PrivacyAmountText(
        value,
        privacyModeEnabled = false,
        modifier = Modifier.semantics { contentDescription = description },
        color = color,
        fontSize = TandemTypography.compactBody,
        fontWeight = FontWeight.SemiBold,
        fractionDigits = fractionDigits,
    )
}
