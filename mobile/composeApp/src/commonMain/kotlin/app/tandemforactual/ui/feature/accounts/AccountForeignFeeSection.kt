@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.foreignFeeTerms
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveForeignTransactionFee
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.CategoryChoiceDialog
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.toRateBasisPoints
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.foreign_fee_category
import app.tandemforactual.ui.generated.resources.foreign_fee_category_unset
import app.tandemforactual.ui.generated.resources.foreign_fee_error_flat
import app.tandemforactual.ui.generated.resources.foreign_fee_error_percent
import app.tandemforactual.ui.generated.resources.foreign_fee_flat
import app.tandemforactual.ui.generated.resources.foreign_fee_intro
import app.tandemforactual.ui.generated.resources.foreign_fee_percent
import app.tandemforactual.ui.generated.resources.foreign_fee_save
import app.tandemforactual.ui.generated.resources.foreign_fee_saved
import app.tandemforactual.ui.generated.resources.foreign_fee_split
import app.tandemforactual.ui.generated.resources.foreign_fee_split_ask
import app.tandemforactual.ui.generated.resources.foreign_fee_split_included
import app.tandemforactual.ui.generated.resources.foreign_fee_split_separate
import app.tandemforactual.ui.generated.resources.foreign_fee_summary_empty
import app.tandemforactual.ui.generated.resources.foreign_fee_summary_none
import app.tandemforactual.ui.generated.resources.foreign_fee_terms
import app.tandemforactual.ui.generated.resources.foreign_fee_title
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The account's foreign transaction fee: what it charges abroad, how the fee is recorded and its category. */
@Composable
internal fun AccountForeignFeeSection(
    account: LiveAccountSummary,
    currency: String?,
    month: LiveBudgetMonthSummary?,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val categories =
        month
            ?.groups
            .orEmpty()
            .filterNot { it.isIncome }
            .flatMap { it.categories }
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable(account.id) { mutableStateOf(false) }
    val fee = mobileSession.planning.foreignTransactionFees[account.id]
    SectionCard(stringResource(Res.string.foreign_fee_title)) {
        ListRow(
            stringResource(Res.string.foreign_fee_terms),
            foreignFeeSummary(state, fee, currency, categories),
            leading = RowLeading.Icon(Lucide.Coins),
            onClick = if (state.readOnlyMode) null else ({ editing = true }),
        )
    }
    ForeignFeeSheet(
        account.takeIf { editing },
        fee,
        currency,
        state,
        categories,
        onSave = { saved ->
            editing = false
            val budgetId = state.selectedBudgetId
            scope.launch {
                mobileSession.savePlanningWithUndo(budgetId, uiText(Res.string.foreign_fee_saved)) {
                    mobileSession.planning.saveForeignTransactionFee(budgetId, saved)
                }
            }
        },
        onDismiss = { editing = false },
    )
}

@Composable
private fun foreignFeeSummary(
    state: AppState,
    fee: ForeignTransactionFee?,
    currency: String?,
    categories: List<LiveCategorySummary>,
): String {
    if (fee == null || !fee.isSet) return stringResource(Res.string.foreign_fee_summary_empty)
    val terms = state.foreignFeeTerms(fee, currency).ifEmpty { stringResource(Res.string.foreign_fee_summary_none) }
    val category = fee.categoryId?.let { id -> categories.firstOrNull { it.id == id }?.name?.let { maskedName(it) } }
    return listOfNotNull(terms, stringResource(splitName(fee.split)), category).joinToString(" · ")
}

private fun splitName(split: ForeignFeeSplit): StringResource =
    when (split) {
        ForeignFeeSplit.UNSET -> Res.string.foreign_fee_split_ask
        ForeignFeeSplit.SEPARATE -> Res.string.foreign_fee_split_separate
        ForeignFeeSplit.INCLUDED -> Res.string.foreign_fee_split_included
    }

@Composable
private fun ForeignFeeSheet(
    account: LiveAccountSummary?,
    fee: ForeignTransactionFee?,
    currency: String?,
    state: AppState,
    categories: List<LiveCategorySummary>,
    onSave: (ForeignTransactionFee) -> Unit,
    onDismiss: () -> Unit,
) {
    val form = remember(account) { ForeignFeeForm(fee) }
    var choosingCategory by remember { mutableStateOf(false) }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = account != null, onDismissRequest = onDismiss, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(stringResource(Res.string.foreign_fee_title), onClose = onDismiss) },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.foreign_fee_save),
                        onClick = {
                            if (account != null && keypad.commit()) form.toFee(account.id)?.let(onSave)
                        },
                    )
                },
            ) {
                Text(stringResource(Res.string.foreign_fee_intro), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
                ForeignFeeFormFields(form, currency ?: state.budgetCurrencyCode, state.budgetDisplaySettings, categories) {
                    choosingCategory = true
                }
            }
        }
    }
    CategoryChoiceDialog(choosingCategory, categories, onDismiss = { choosingCategory = false }) {
        form.categoryId = it
        choosingCategory = false
    }
}

@Composable
private fun ForeignFeeFormFields(
    form: ForeignFeeForm,
    currency: String,
    settings: BudgetDisplaySettings?,
    categories: List<LiveCategorySummary>,
    onPickCategory: () -> Unit,
) {
    FormNumberField(
        "fee.percent",
        stringResource(Res.string.foreign_fee_percent),
        percentSpec(),
        form.percent,
        { form.percent = it },
        optional = true,
    )
    FormNumberField(
        "fee.flat",
        stringResource(Res.string.foreign_fee_flat, currency),
        budgetMoneySpec(settings),
        form.flat,
        { form.flat = it },
        optional = true,
    )
    Text(stringResource(Res.string.foreign_fee_split), color = tandemPalette.text, fontSize = TandemTypography.body)
    WrappingFilterPills(
        listOf(ForeignFeeSplit.UNSET, ForeignFeeSplit.SEPARATE, ForeignFeeSplit.INCLUDED).map { it to stringResource(splitName(it)) },
        form.split,
        { form.split = it },
    )
    ListRow(
        stringResource(Res.string.foreign_fee_category),
        categories.firstOrNull { it.id == form.categoryId }?.name ?: stringResource(Res.string.foreign_fee_category_unset),
        leading = RowLeading.Icon(Lucide.PiggyBank),
        onClick = onPickCategory,
    )
    form.error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
}

/** The fee sheet as typed. */
private class ForeignFeeForm(
    fee: ForeignTransactionFee?,
) {
    var percent by mutableStateOf(
        fee
            ?.percentBasisPoints
            ?.takeIf { it > 0 }
            ?.toLong()
            ?.hundredthsText(),
    )
    var flat by mutableStateOf(fee?.flatMinor?.takeIf { it > 0 }?.hundredthsText())
    var split by mutableStateOf(fee?.split ?: ForeignFeeSplit.UNSET)
    var categoryId by mutableStateOf(fee?.categoryId)
    var error by mutableStateOf<StringResource?>(null)

    /** The fee the sheet describes, or null after pointing out what to fix. */
    fun toFee(accountId: String): ForeignTransactionFee? {
        val basisPoints = if (percent == null) 0 else percent.toRateBasisPoints()
        val flatMinor = if (flat == null) 0L else flat.toHundredths()?.takeIf { it >= 0 }
        error =
            when {
                basisPoints == null -> Res.string.foreign_fee_error_percent
                flatMinor == null -> Res.string.foreign_fee_error_flat
                else -> null
            }
        if (basisPoints == null || flatMinor == null) return null
        return ForeignTransactionFee(accountId, basisPoints, flatMinor, split, categoryId)
    }
}
