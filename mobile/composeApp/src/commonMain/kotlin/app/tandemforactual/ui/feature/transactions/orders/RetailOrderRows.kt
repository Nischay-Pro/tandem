@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.orders

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.orders.OrderMatch
import app.tandemforactual.data.orders.OrderMatchKind
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.spreadProportionally
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptItemCategoryPicker
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retail_orders_bring_back
import app.tandemforactual.ui.generated.resources.retail_orders_candidates_title
import app.tandemforactual.ui.generated.resources.retail_orders_confirm
import app.tandemforactual.ui.generated.resources.retail_orders_items_hint
import app.tandemforactual.ui.generated.resources.retail_orders_items_more
import app.tandemforactual.ui.generated.resources.retail_orders_items_title
import app.tandemforactual.ui.generated.resources.retail_orders_keep_category
import app.tandemforactual.ui.generated.resources.retail_orders_matches
import app.tandemforactual.ui.generated.resources.retail_orders_order_count
import app.tandemforactual.ui.generated.resources.retail_orders_paid_in_part
import app.tandemforactual.ui.generated.resources.retail_orders_refund
import app.tandemforactual.ui.generated.resources.retail_orders_set_aside_one
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PackageCheck
import com.composables.icons.lucide.ShoppingBag
import com.composables.icons.lucide.Tags
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One row per match: the store, what was bought, when, and the transaction it matches when there is just one. */
@Composable
internal fun OrderMatchRows(
    state: AppState,
    matches: List<OrderMatch>,
    onOpen: ((OrderMatch) -> Unit)?,
    onToggleAside: ((OrderMatch, String) -> Unit)?,
    setAside: Boolean = false,
) {
    matches.forEachIndexed { index, match ->
        if (index > 0) DividerLine()
        val first = match.charges.first()
        val retailer = first.order.retailer
        val orderCount = match.charges.distinctBy { it.order.recordId }.size
        val countLabel = pluralStringResource(Res.plurals.retail_orders_order_count, orderCount, retailer, formatInteger(orderCount))
        val title = if (orderCount > 1) countLabel else retailer
        val label = itemsLabel(match)
        ListRow(
            title,
            subtitle =
                listOfNotNull(
                    stringResource(Res.string.retail_orders_refund).takeIf { match.amountMinor > 0 },
                    label,
                    formatLiveDate(match.date),
                    match.candidates
                        .singleOrNull()
                        ?.takeIf { match.kind == OrderMatchKind.CONFIDENT }
                        ?.let { stringResource(Res.string.retail_orders_matches, it.payee.ifBlank { it.account }) },
                    stringResource(Res.string.retail_orders_paid_in_part).takeIf { match.kind == OrderMatchKind.PARTIAL },
                ).joinToString(" · "),
            trailing = state.maskedCurrency(match.amountMinor),
            leading = RowLeading.Payee(retailer, Lucide.ShoppingBag),
            options = ListRowOptions(showChevron = onOpen != null, muted = setAside),
            onClick = onOpen?.let { open -> { open(match) } },
            trailingContent =
                if (onToggleAside != null) {
                    {
                        AsideButton(setAside, label) { onToggleAside(match, first.charge.key) }
                    }
                } else {
                    null
                },
        )
    }
}

@Composable
private fun AsideButton(
    setAside: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    TandemIconButton(
        if (setAside) Lucide.ArchiveRestore else Lucide.EyeOff,
        stringResource(if (setAside) Res.string.retail_orders_bring_back else Res.string.retail_orders_set_aside_one, label),
        sizeDp = 40,
        iconSizeDp = 18,
        onClick = onClick,
    )
}

@Composable
private fun itemsLabel(match: OrderMatch): String {
    val items = match.items
    val order = match.charges.first().order
    val first = items.firstOrNull()?.name ?: order.id
    val more = items.size - 1
    val label = pluralStringResource(Res.plurals.retail_orders_items_more, more.coerceAtLeast(1), first, formatInteger(more))
    return if (more > 0) label else first
}

/** The transactions an order could be, for the person to say which one paid for it. */
@Composable
internal fun OrderCandidatesSheet(
    state: AppState,
    match: OrderMatch?,
    onDismiss: () -> Unit,
    onPick: (OrderMatch, Int) -> Unit,
) {
    var shown by remember { mutableStateOf(match) }
    if (match != null) shown = match
    TandemTaskSheet(visible = match != null, onDismissRequest = onDismiss, onDismissed = { shown = null }) {
        val current = shown ?: return@TandemTaskSheet
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.retail_orders_candidates_title), onClose = onDismiss) },
        ) {
            OrderMatchRows(state, listOf(current), null, null)
            DividerLine()
            current.candidates.forEachIndexed { index, transaction ->
                if (index > 0) DividerLine()
                TransactionRow(state, transaction) { onPick(current, index) }
            }
        }
    }
}

@Composable
private fun TransactionRow(
    state: AppState,
    transaction: OrderTransaction,
    onClick: (() -> Unit)?,
) {
    ListRow(
        transaction.payee.ifBlank { transaction.account },
        subtitle = listOf(formatLiveDate(transaction.date), transaction.account).filter(String::isNotBlank).joinToString(" · "),
        trailing = state.maskedCurrency(transaction.amountMinor),
        leading = RowLeading.Payee(transaction.payee, Lucide.ShoppingBag),
        options = ListRowOptions(showChevron = onClick != null),
        onClick = onClick,
    )
}

/**
 * The order's items as they will be written: each with its share of the transaction and its category, which a tap
 * changes. One item only sets the transaction's category; two or more split it.
 */
@Composable
internal fun OrderItemsSheet(
    state: AppState,
    pick: OrderPick?,
    categoryNames: Map<String, String>,
    categories: () -> CategoryPickerModel,
    onDismiss: () -> Unit,
    onConfirm: (OrderPick) -> Unit,
) {
    var shown by remember { mutableStateOf<OrderPick?>(null) }
    var source by remember { mutableStateOf<OrderPick?>(null) }
    if (pick != null && pick !== source) {
        source = pick
        shown = pick
    }
    var picking by remember { mutableStateOf<Int?>(null) }
    TandemTaskSheet(visible = pick != null, onDismissRequest = onDismiss, onDismissed = { shown = null }, fullScreen = true) {
        val current = shown ?: return@TandemTaskSheet
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(Res.string.retail_orders_items_title),
                    onClose = onDismiss,
                    leadingIcon = Lucide.PackageCheck,
                )
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.retail_orders_confirm),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                ) { onConfirm(current) }
            },
        ) {
            TransactionRow(state, current.transaction, null)
            Text(stringResource(Res.string.retail_orders_items_hint), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
            OrderItemRows(state, current, categoryNames) { picking = it }
        }
    }
    ReceiptItemCategoryPicker(
        picking?.let {
            shown?.categories?.getOrNull(it).orEmpty()
        },
        categories,
        onDismiss = { picking = null },
    ) { id, _ ->
        val index = picking
        val current = shown
        if (index != null && current != null) {
            shown = current.copy(categories = current.categories.toMutableList().also { it[index] = id })
        }
        picking = null
    }
}

@Composable
private fun OrderItemRows(
    state: AppState,
    current: OrderPick,
    categoryNames: Map<String, String>,
    onPick: (Int) -> Unit,
) {
    val items = current.match.items
    val shares = spreadProportionally(items.map { it.amountMinor }, abs(current.transaction.amountMinor))
    val sign = if (current.transaction.amountMinor < 0) -1 else 1
    items.forEachIndexed { index, item ->
        DividerLine()
        val categoryId = current.categories.getOrNull(index)
        val name = categoryId?.let { categoryNames[it] }
        ListRow(
            item.name,
            subtitle = name ?: stringResource(Res.string.retail_orders_keep_category),
            trailing = state.maskedCurrency(shares[index] * sign),
            leading = categoryId?.let { state.categoryLeading(it, name.orEmpty()) } ?: RowLeading.Icon(ConceptIcons.category),
            options = ListRowOptions(dense = true, showChevron = false),
            onClick = { onPick(index) },
        )
    }
}
