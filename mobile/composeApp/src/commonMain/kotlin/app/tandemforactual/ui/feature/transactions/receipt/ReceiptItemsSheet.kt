@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.receipt

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_adjustments
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_apply
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_choose
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_found
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_hint
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_include
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_leave_out
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_left_out
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_needs_two
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_split
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_subtotal
import app.tandemforactual.ui.generated.resources.transactions_receipt_items_total
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Split
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Offers to split the new transaction by the items a receipt scan found, once it found at least two. The split covers
 * the form's amount, so tax and discounts are spread over the items.
 */
@Composable
internal fun ReceiptItemsSplit(
    state: AppState,
    lines: List<String>?,
    categories: () -> CategoryPickerModel,
) {
    val items = remember(lines) { lines?.let(::parseReceiptItems).orEmpty() }
    var open by remember(lines) { mutableStateOf(false) }
    val total = state.parseAmountMinorUnits(state.transactionAmount)?.let(::abs)?.takeIf { it > 0 } ?: items.sumOf { it.amountMinor }
    AnimatedReveal(visible = items.size >= 2 && state.transactionSplit == null) {
        SectionCard(title = "") {
            ListRow(
                stringResource(Res.string.transactions_receipt_items_split),
                subtitle = pluralStringResource(Res.plurals.transactions_receipt_items_found, items.size, items.size),
                leading = RowLeading.Icon(Lucide.Split),
                onClick = { open = true },
            )
        }
    }
    ReceiptItemsSheet(open, state, items, total, categories, onDismiss = { open = false }) { draft ->
        state.transactionSplit = draft
        open = false
    }
}

/**
 * The receipt's items, each sent to a category, turned into the new transaction's split. Every item starts in the
 * form's category, so only the ones that belong elsewhere need a tap; lines that aren't items can be left out.
 */
@Composable
internal fun ReceiptItemsSheet(
    visible: Boolean,
    state: AppState,
    items: List<ReceiptLineItem>,
    totalMinor: Long,
    categories: () -> CategoryPickerModel,
    onDismiss: () -> Unit,
    onApply: (TransactionSplitDraft) -> Unit,
) {
    var choices by remember(items, state.newTransactionCategoryId) {
        mutableStateOf(items.map { ReceiptItemChoice(state.newTransactionCategoryId, state.transactionCategory) })
    }
    var picking by remember(items) { mutableStateOf<Int?>(null) }
    val split = receiptItemSplit(items, choices, totalMinor) { state.formatAmount(it) }
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}, fullScreen = true) {
        SheetCard(
            scrollBody = false,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.transactions_receipt_items_split),
                    onClose = onDismiss,
                    leadingIcon = Lucide.ReceiptText,
                )
            },
            actions = {
                AnimatedReveal(visible = split == null) {
                    Text(
                        stringResource(Res.string.transactions_receipt_items_needs_two),
                        color = tandemPalette.muted,
                        fontSize = TandemTypography.compactBody,
                    )
                }
                val count =
                    choices
                        .filterNot { it.leftOut }
                        .map { it.categoryId }
                        .filter(String::isNotBlank)
                        .distinct()
                        .size
                TandemActionButton(
                    pluralStringResource(Res.plurals.transactions_receipt_items_apply, count, count),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = split != null,
                ) { split?.let(onApply) }
            },
        ) {
            Text(
                stringResource(Res.string.transactions_receipt_items_hint),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(items) { index, item ->
                    if (index > 0) DividerLine()
                    ReceiptItemRow(state, item, choices[index], onPick = { picking = index }) {
                        choices = choices.toMutableList().also { it[index] = it[index].copy(leftOut = !it[index].leftOut) }
                    }
                }
                item { ReceiptItemsTotals(state, items, choices, totalMinor) }
            }
        }
    }
    ReceiptItemCategoryPicker(picking?.let { choices[it].categoryId }, categories, onDismiss = { picking = null }) { id, name ->
        picking?.let { index -> choices = choices.toMutableList().also { it[index] = ReceiptItemChoice(id, name) } }
        picking = null
    }
}

@Composable
private fun ReceiptItemRow(
    state: AppState,
    item: ReceiptLineItem,
    choice: ReceiptItemChoice,
    onPick: () -> Unit,
    onToggle: () -> Unit,
) {
    ListRow(
        item.name,
        subtitle =
            when {
                choice.leftOut -> stringResource(Res.string.transactions_receipt_items_left_out)
                choice.categoryId.isBlank() -> stringResource(Res.string.transactions_receipt_items_choose)
                else -> choice.categoryName
            },
        trailing = state.maskedCurrency(item.amountMinor),
        leading =
            when {
                choice.leftOut -> RowLeading.Icon(Lucide.EyeOff)
                choice.categoryId.isBlank() -> RowLeading.Icon(ConceptIcons.category)
                else -> state.categoryLeading(choice.categoryId, choice.categoryName)
            },
        options = ListRowOptions(dense = true, muted = choice.leftOut, showChevron = false),
        onClick = onPick.takeUnless { choice.leftOut },
        trailingContent = {
            TandemIconButton(
                if (choice.leftOut) Lucide.Undo2 else Lucide.X,
                stringResource(
                    if (choice.leftOut) Res.string.transactions_receipt_items_include else Res.string.transactions_receipt_items_leave_out,
                    item.name,
                ),
                sizeDp = 40,
                iconSizeDp = 18,
                onClick = onToggle,
            )
        },
    )
}

/** What the kept items add up to, what tax and discounts add on top, and the total they are spread to. */
@Composable
private fun ReceiptItemsTotals(
    state: AppState,
    items: List<ReceiptLineItem>,
    choices: List<ReceiptItemChoice>,
    totalMinor: Long,
) {
    val itemsMinor = items.zip(choices).filterNot { it.second.leftOut }.sumOf { it.first.amountMinor }
    val options = ListRowOptions(dense = true, showChevron = false)
    DividerLine()
    ListRow(
        stringResource(Res.string.transactions_receipt_items_subtotal),
        trailing = state.maskedCurrency(itemsMinor),
        leading = RowLeading.None,
        options = options,
    )
    ListRow(
        stringResource(Res.string.transactions_receipt_items_adjustments),
        trailing = state.maskedCurrency(totalMinor - itemsMinor),
        leading = RowLeading.None,
        options = options,
    )
    ListRow(
        stringResource(Res.string.transactions_receipt_items_total),
        trailing = state.maskedCurrency(totalMinor),
        leading = RowLeading.None,
        options = options,
    )
}

@Composable
internal fun ReceiptItemCategoryPicker(
    selectedId: String?,
    categories: () -> CategoryPickerModel,
    onDismiss: () -> Unit,
    onPick: (String, String) -> Unit,
) {
    val model = remember(selectedId != null) { if (selectedId != null) categories() else null }
    CategoryPickerDialog(
        visible = selectedId != null,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.transactions_receipt_items_choose),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = model?.values.orEmpty().filter { it.id.isNotBlank() },
                groups = model?.groups.orEmpty(),
                balances = null,
            ),
        selectedId = selectedId.orEmpty(),
        onSelect = { onPick(it.id, it.label) },
        onDismiss = onDismiss,
    )
}
