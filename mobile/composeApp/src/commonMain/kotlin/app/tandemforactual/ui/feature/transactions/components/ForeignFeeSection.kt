@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.CheckBoxRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.foreign_fee_amount
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_amount
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_included
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_remember
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_remember_detail
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_separate
import app.tandemforactual.ui.generated.resources.foreign_fee_ask_text
import app.tandemforactual.ui.generated.resources.foreign_fee_category_detail
import app.tandemforactual.ui.generated.resources.foreign_fee_category_none
import app.tandemforactual.ui.generated.resources.foreign_fee_category_title
import app.tandemforactual.ui.generated.resources.foreign_fee_label_field
import app.tandemforactual.ui.generated.resources.foreign_fee_split_toggle
import app.tandemforactual.ui.generated.resources.foreign_fee_split_toggle_ask
import app.tandemforactual.ui.generated.resources.foreign_fee_split_toggle_included
import app.tandemforactual.ui.generated.resources.foreign_fee_split_toggle_separate
import app.tandemforactual.ui.generated.resources.foreign_fee_title
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The fee the card added, its name, and on a new transaction whether it gets its own line; hidden when there's no fee. */
@Composable
internal fun ForeignFeeFields(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    if (!entry.showsFee(state.transactionType)) return
    val account = form.account
    val focus: (Boolean) -> Unit = { if (it) form.amountEntry.keypadVisible = false }
    TextFieldCard(
        stringResource(Res.string.foreign_fee_amount, account.code),
        entry.feeText ?: state.formatAmount(entry.feeMinor),
        { entry.typeFee(it, state, account) },
        TextFieldOptions(
            placeholder = state.formatAmount(0),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            onFocusedChange = focus,
        ),
    )
    TextFieldCard(
        stringResource(Res.string.foreign_fee_label_field),
        entry.feeLabel ?: entry.defaultFeeLabel,
        { entry.typeFeeLabel(it, state) },
        TextFieldOptions(singleLine = false, onFocusedChange = focus),
    )
    if (!form.splitsFee || state.transactionType == TRANSFER) return
    val split = form.feeSplit
    val detail =
        when (split) {
            ForeignFeeSplit.SEPARATE -> Res.string.foreign_fee_split_toggle_separate
            ForeignFeeSplit.INCLUDED -> Res.string.foreign_fee_split_toggle_included
            ForeignFeeSplit.UNSET -> Res.string.foreign_fee_split_toggle_ask
        }
    ToggleRow(stringResource(Res.string.foreign_fee_split_toggle), stringResource(detail), checked = split == ForeignFeeSplit.SEPARATE) {
        entry.splitOverride = if (it) ForeignFeeSplit.SEPARATE else ForeignFeeSplit.INCLUDED
    }
}

/** The first-time question about how to record the fee, and the category picker for a fee on its own line. */
@Composable
internal fun ForeignFeeDialogs(save: ForeignFeeSave) {
    val choice = save.choice
    val dismiss = { save.cancel() }
    TandemChoiceDialog(visible = choice.asking, onDismissRequest = dismiss) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.foreign_fee_title), onClose = dismiss, leadingIcon = Lucide.Coins) },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.foreign_fee_ask_separate),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                ) { save.answer(ForeignFeeSplit.SEPARATE) }
                TandemActionButton(
                    stringResource(Res.string.foreign_fee_ask_included),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                ) { save.answer(ForeignFeeSplit.INCLUDED) }
            },
        ) {
            Text(stringResource(Res.string.foreign_fee_ask_text), color = tandemPalette.text, fontSize = TandemTypography.body)
            val form = save.form
            val amount = save.state.maskedAccountMoney(form.entry.feeMinor, form.account.code)
            Text(
                stringResource(Res.string.foreign_fee_ask_amount, amount, form.entry.feeLabel ?: form.entry.defaultFeeLabel),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
            CheckBoxRow(
                stringResource(Res.string.foreign_fee_ask_remember),
                stringResource(Res.string.foreign_fee_ask_remember_detail),
                choice.rememberChoice,
                enabled = true,
            ) { choice.rememberChoice = it }
        }
    }
    ForeignFeeCategoryDialog(save)
}

@Composable
private fun ForeignFeeCategoryDialog(save: ForeignFeeSave) {
    val close = { save.pickCategory(null) }
    TandemChoiceDialog(visible = save.choice.pickingCategory, onDismissRequest = close) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.foreign_fee_category_title), onClose = close, leadingIcon = Lucide.Coins)
            },
        ) {
            Text(
                stringResource(Res.string.foreign_fee_category_detail),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
            val categories = save.categories()
            if (categories.isEmpty()) {
                Text(
                    stringResource(Res.string.foreign_fee_category_none),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                )
            }
            categories.forEach { category ->
                ListRow(
                    category.name,
                    leading = RowLeading.Category(category.id, category.name),
                    onClick = { save.pickCategory(category.id) },
                )
            }
        }
    }
}
