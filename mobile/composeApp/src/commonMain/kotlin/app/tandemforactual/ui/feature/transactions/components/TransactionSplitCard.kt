@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.wholeLine
import app.tandemforactual.ui.core.state.withRemainingIn
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.design.buttons.HeaderTextButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.BringIntoViewWhileOpening
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.transactions_remove_split
import app.tandemforactual.ui.generated.resources.transactions_split
import app.tandemforactual.ui.generated.resources.transactions_split_add_category
import app.tandemforactual.ui.generated.resources.transactions_split_amount_for
import app.tandemforactual.ui.generated.resources.transactions_split_assigned
import app.tandemforactual.ui.generated.resources.transactions_split_incomplete
import app.tandemforactual.ui.generated.resources.transactions_split_left
import app.tandemforactual.ui.generated.resources.transactions_split_left_hidden
import app.tandemforactual.ui.generated.resources.transactions_split_left_to_split
import app.tandemforactual.ui.generated.resources.transactions_split_over
import app.tandemforactual.ui.generated.resources.transactions_split_over_hidden
import app.tandemforactual.ui.generated.resources.transactions_split_part_number
import app.tandemforactual.ui.generated.resources.transactions_split_remove
import app.tandemforactual.ui.generated.resources.transactions_split_transaction
import app.tandemforactual.ui.generated.resources.transactions_split_use_remaining
import app.tandemforactual.ui.generated.resources.transactions_split_use_remaining_hidden
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Split
import com.composables.icons.lucide.X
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
    offBudget: Boolean = false,
) {
    val split = state.transactionSplit ?: return
    val parse = state::parseAmountMinorUnits
    val remaining = split.remaining(totalMinor, parse)
    SectionCard(
        stringResource(Res.string.transactions_split),
        splitStatus(state, remaining, split.isReady(totalMinor, parse, needsCategories = !offBudget)),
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
                number = index + 1,
                leftMinor = remaining,
                totalMinor = totalMinor,
                offBudget = offBudget,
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
            trailing = state.maskedCurrency(remaining),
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
        state.privacyModeEnabled && remaining > 0 -> stringResource(Res.string.transactions_split_left_hidden)
        state.privacyModeEnabled -> stringResource(Res.string.transactions_split_over_hidden)
        remaining > 0 -> stringResource(Res.string.transactions_split_left, state.formatCurrency(remaining))
        else -> stringResource(Res.string.transactions_split_over, state.formatCurrency(-remaining))
    }

/**
 * A line's category and its share of the amount, with a way to drop the line. While its
 * amount is being typed, "Use remaining" adds the amount left to assign to this part.
 */
@Composable
private fun SplitLineRow(
    state: AppState,
    line: SplitLine,
    number: Int,
    leftMinor: Long,
    totalMinor: Long,
    offBudget: Boolean,
    onChooseCategory: () -> Unit,
) {
    val keypad = currentNumberKeypad()
    val id = "split.${line.key}"
    val transferLabel = stringResource(Res.string.transactions_type_transfer)
    val partName = line.categoryName.ifBlank { if (line.budgetTransfer) transferLabel else "" }
    val partNumber = stringResource(Res.string.transactions_split_part_number, number)
    val partLabel = partName.ifBlank { partNumber }
    Column(Modifier.padding(bottom = TandemSpacing.small), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        SplitLineHeader(state, line, SplitPartNames(partName, partLabel, partNumber, transferLabel), keypad, offBudget, onChooseCategory)
        val inView = remember { BringIntoViewRequester() }
        val active = keypad.activeId == id
        val showRemaining = active && leftMinor != 0L
        BringIntoViewWhileOpening(keypad, active, inView)
        LaunchedEffect(showRemaining) {
            if (showRemaining) {
                withFrameNanos { }
                inView.bringIntoView()
            }
        }
        Column(Modifier.bringIntoViewRequester(inView), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            AmountTextField(
                state.budgetDisplaySettings,
                id,
                stringResource(Res.string.transactions_split_amount_for, partLabel),
                line.amountText,
                { state.transactionSplit = state.transactionSplit?.setAmount(line.key, it) },
                Modifier.padding(horizontal = TandemSpacing.medium),
                negative = true,
            )
            if (showRemaining) {
                TandemActionButton(
                    if (state.privacyModeEnabled) {
                        stringResource(Res.string.transactions_split_use_remaining_hidden)
                    } else {
                        stringResource(Res.string.transactions_split_use_remaining, state.formatCurrency(leftMinor))
                    },
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.medium),
                    icon = Lucide.Split,
                ) {
                    if (keypad.commit()) {
                        keypad.close()
                        state.transactionSplit =
                            state.transactionSplit?.withRemainingIn(
                                line.key,
                                totalMinor,
                                state::parseAmountMinorUnits,
                            ) { state.formatAmount(it) }
                    }
                }
            }
        }
    }
}

/** A part's category or transfer name, what to call it aloud, its number and the word for a transfer. */
private class SplitPartNames(
    val shown: String,
    val spoken: String,
    val number: String,
    val transfer: String,
)

@Composable
private fun SplitLineHeader(
    state: AppState,
    line: SplitLine,
    names: SplitPartNames,
    keypad: NumberKeypadState,
    offBudget: Boolean,
    onChooseCategory: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(end = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Box(Modifier.weight(1f)) {
            if (offBudget) {
                ListRow(
                    stringResource(Res.string.bank_off_budget),
                    leading = RowLeading.Icon(ConceptIcons.category),
                    options = ListRowOptions(dense = true, showChevron = false),
                )
            } else if (line.budgetTransfer) {
                ListRow(
                    names.shown,
                    subtitle = names.transfer.takeIf { it != names.shown },
                    leading = RowLeading.Icon(Lucide.ArrowLeftRight),
                    options = ListRowOptions(dense = true, showChevron = false),
                )
            } else {
                TransactionPickerRow(
                    line.categoryName,
                    stringResource(Res.string.route_choose_category),
                    ConceptIcons.category,
                    spokenName = names.number,
                    problem = goneChoiceProblem(state.replacedCategoryGone && line.categoryId.isBlank()),
                    onClick = onChooseCategory,
                )
            }
        }
        IconButton(
            onClick = {
                keypad.close()
                state.removeSplitPart(line.key)
            },
        ) {
            Icon(
                Lucide.X,
                contentDescription = stringResource(Res.string.transactions_split_remove, names.spoken),
                tint = tandemPalette.muted,
            )
        }
    }
}
