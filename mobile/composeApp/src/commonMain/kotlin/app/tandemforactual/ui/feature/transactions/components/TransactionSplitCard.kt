@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.finishAmount
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.wholeLine
import app.tandemforactual.ui.design.buttons.HeaderTextButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.templates.amountFractionTransformation
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.transactions_remove_split
import app.tandemforactual.ui.generated.resources.transactions_split
import app.tandemforactual.ui.generated.resources.transactions_split_add_category
import app.tandemforactual.ui.generated.resources.transactions_split_amount_for
import app.tandemforactual.ui.generated.resources.transactions_split_assigned
import app.tandemforactual.ui.generated.resources.transactions_split_incomplete
import app.tandemforactual.ui.generated.resources.transactions_split_left
import app.tandemforactual.ui.generated.resources.transactions_split_left_to_split
import app.tandemforactual.ui.generated.resources.transactions_split_over
import app.tandemforactual.ui.generated.resources.transactions_split_remove
import app.tandemforactual.ui.generated.resources.transactions_split_this_part
import app.tandemforactual.ui.generated.resources.transactions_split_transaction
import app.tandemforactual.ui.generated.resources.transactions_split_use_remaining
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Split
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.stringResource

/** Starts splitting the transaction, with the form's category and amount on the first line. */
@Composable
internal fun TransactionSplitButton(
    state: AppState,
    onDismissKeypad: () -> Unit,
) {
    TandemActionButton(stringResource(Res.string.transactions_split_transaction), TandemActionButtonTone.NEUTRAL, icon = Lucide.Split) {
        onDismissKeypad()
        state.transactionSplit =
            TransactionSplitDraft.start(state.transactionAmount, state.newTransactionCategoryId, state.transactionCategory)
    }
}

/**
 * Splits the transaction across categories: a line per category with its share of the amount, and how much is still
 * unassigned. Saving waits until the lines add up to the total, as Actual requires.
 */
@Composable
internal fun TransactionSplitCard(
    state: AppState,
    navigation: AppNavigation,
    totalMinor: Long,
    onDismissKeypad: () -> Unit,
) {
    val split = state.transactionSplit ?: return
    val parse = state::parseAmountMinorUnits
    val remaining = split.remaining(totalMinor, parse)
    SectionCard(
        stringResource(Res.string.transactions_split),
        splitStatus(state, remaining, split.isReady(totalMinor, parse)),
        actionContent = {
            HeaderTextButton(stringResource(Res.string.transactions_remove_split)) {
                state.stopSplitting(split.wholeLine(totalMinor, parse))
            }
        },
    ) {
        split.lines.forEachIndexed { index, line ->
            if (index > 0) DividerLine()
            SplitLineRow(
                state,
                line,
                leftMinor = remaining,
            ) {
                onDismissKeypad()
                state.transactionSplit = split.choosingCategoryFor(line.key)
                navigation.open(AppRoute.CHOOSE_CATEGORY)
            }
        }
        DividerLine()
        val addCategory = stringResource(Res.string.transactions_split_add_category)
        TransactionPickerRow(addCategory, addCategory, Lucide.Plus, trailing = {}) {
            state.transactionSplit = split.addLine()
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.transactions_split_left_to_split),
            trailing = state.formatCurrency(remaining),
            leading = RowLeading.Icon(Lucide.Scale),
            options =
                ListRowOptions(
                    trailingColor = if (remaining < 0) tandemPalette.negative else null,
                    dense = true,
                    showChevron = false,
                ),
        )
    }
}

/** Goes back to one transaction, in the category of [kept] or in none. */
private fun AppState.stopSplitting(kept: SplitLine?) {
    val line = kept?.takeUnless(SplitLine::budgetTransfer)
    transactionCategory = line?.categoryName.orEmpty()
    newTransactionCategoryId = line?.categoryId.orEmpty()
    transactionSplit = null
}

/** Removes a part and leaves its amount to assign, or stops splitting once it was the last, as Actual does. */
private fun AppState.removeSplitPart(key: Int) {
    val left = transactionSplit?.removeLine(key)
    if (left == null) stopSplitting(null) else transactionSplit = left
}

@Composable
private fun splitStatus(
    state: AppState,
    remaining: Long,
    isReady: Boolean,
): String =
    when {
        remaining == 0L && isReady -> stringResource(Res.string.transactions_split_assigned)
        remaining == 0L -> stringResource(Res.string.transactions_split_incomplete)
        remaining > 0 -> stringResource(Res.string.transactions_split_left, state.formatCurrency(remaining))
        else -> stringResource(Res.string.transactions_split_over, state.formatCurrency(-remaining))
    }

/**
 * A line's category and its share of the amount, with a way to drop the line. While its
 * amount is being typed, "Use remaining" sets this part to the amount left to assign, as Actual does.
 */
@Composable
private fun SplitLineRow(
    state: AppState,
    line: SplitLine,
    leftMinor: Long,
    onChooseCategory: () -> Unit,
) {
    val parse = state::parseAmountMinorUnits
    val focus =
        rememberSplitAmountFocus {
            state.transactionSplit = state.transactionSplit?.finishAmount(line.key, parse, state::formatAmount)
        }
    Column(Modifier.bringIntoViewRequester(focus.requester)) {
        SplitLineFields(state, line, focus, onChooseCategory)
        if (focus.focused) {
            TandemActionButton(
                stringResource(Res.string.transactions_split_use_remaining, state.formatCurrency(kotlin.math.abs(leftMinor))),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth().padding(bottom = TandemSpacing.small),
                icon = Lucide.Split,
                enabled = leftMinor != 0L,
            ) {
                state.transactionSplit = state.transactionSplit?.setAmount(line.key, state.formatAmount(leftMinor))
            }
        }
    }
}

@Composable
private fun SplitLineFields(
    state: AppState,
    line: SplitLine,
    focus: SplitAmountFocus,
    onChooseCategory: () -> Unit,
) {
    val transferLabel = stringResource(Res.string.transactions_type_transfer)
    val partName = line.categoryName.ifBlank { if (line.budgetTransfer) transferLabel else "" }
    Row(
        Modifier.fillMaxWidth().padding(end = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Box(Modifier.weight(1f)) {
            if (line.budgetTransfer) {
                ListRow(
                    partName,
                    subtitle = transferLabel.takeIf { it != partName },
                    leading = RowLeading.Icon(Lucide.ArrowLeftRight),
                    options = ListRowOptions(dense = true, showChevron = false),
                )
            } else {
                TransactionPickerRow(
                    line.categoryName,
                    stringResource(Res.string.route_choose_category),
                    ConceptIcons.category,
                    onClick = onChooseCategory,
                )
            }
        }
        SplitAmountField(state, line.amountText, partName, focus) { text ->
            state.transactionSplit = state.transactionSplit?.setAmount(line.key, text)
        }
        val removedName = partName.ifBlank { stringResource(Res.string.transactions_split_this_part) }
        IconButton(onClick = { state.removeSplitPart(line.key) }) {
            Icon(
                Lucide.X,
                contentDescription = stringResource(Res.string.transactions_split_remove, removedName),
                tint = tandemPalette.muted,
            )
        }
    }
}

@Composable
private fun SplitAmountField(
    state: AppState,
    value: String,
    categoryName: String,
    focus: SplitAmountFocus,
    onValueChange: (String) -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.control)
    val description =
        stringResource(
            Res.string.transactions_split_amount_for,
            categoryName.ifBlank { stringResource(Res.string.transactions_split_this_part) },
        )
    Column(
        Modifier
            .width(112.dp)
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(palette.surface)
            .border(1.dp, palette.border, shape)
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = amountFractionTransformation(state.budgetDisplaySettings?.currencyFractionDigits ?: 2),
            textStyle =
                TextStyle(
                    color = palette.text,
                    fontSize = TandemTypography.body,
                    lineHeight = TandemTypography.bodyLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    fontFeatureSettings = TABULAR_NUMERALS,
                ),
            cursorBrush = SolidColor(palette.accent),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focus.focused = it.isFocused }
                    .semantics {
                        contentDescription = description
                    },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) {
                        Text(
                            state.formatAmount(0),
                            color = palette.muted,
                            fontSize = TandemTypography.body,
                            lineHeight = TandemTypography.bodyLineHeight,
                            style = tabularTextStyle,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** Whether a part's amount field has focus, and how the part is kept in view above the save bar while the keyboard opens. */
private class SplitAmountFocus(
    val requester: BringIntoViewRequester,
) {
    var focused by mutableStateOf(false)
}

/** Tracks the field's focus, keeps it in view while focused, and runs [onFinish] when it loses focus. */
@Composable
private fun rememberSplitAmountFocus(onFinish: () -> Unit): SplitAmountFocus {
    val focus = remember { SplitAmountFocus(BringIntoViewRequester()) }
    val scroll = LocalRouteScrollState.current
    val finish by rememberUpdatedState(onFinish)
    var wasFocused by remember { mutableStateOf(false) }
    LaunchedEffect(focus.focused) {
        if (wasFocused && !focus.focused) finish()
        wasFocused = focus.focused
        if (focus.focused) snapshotFlow { scroll?.maxValue }.collectLatest { focus.requester.bringIntoView() }
    }
    return focus
}
