@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MAX_SHORT_NUMBER_DIGITS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_credit_card
import app.tandemforactual.ui.generated.resources.account_kind_loan
import app.tandemforactual.ui.generated.resources.debt_terms_apr
import app.tandemforactual.ui.generated.resources.debt_terms_carry_balance
import app.tandemforactual.ui.generated.resources.debt_terms_credit_limit
import app.tandemforactual.ui.generated.resources.debt_terms_day_placeholder
import app.tandemforactual.ui.generated.resources.debt_terms_debt_category
import app.tandemforactual.ui.generated.resources.debt_terms_debt_category_none
import app.tandemforactual.ui.generated.resources.debt_terms_due_day
import app.tandemforactual.ui.generated.resources.debt_terms_intro
import app.tandemforactual.ui.generated.resources.debt_terms_minimum_payment
import app.tandemforactual.ui.generated.resources.debt_terms_not_debt
import app.tandemforactual.ui.generated.resources.debt_terms_pay_in_full
import app.tandemforactual.ui.generated.resources.debt_terms_save
import app.tandemforactual.ui.generated.resources.debt_terms_statement_close_day
import app.tandemforactual.ui.generated.resources.debt_terms_summary_apr
import app.tandemforactual.ui.generated.resources.debt_terms_summary_due
import app.tandemforactual.ui.generated.resources.debt_terms_summary_empty
import app.tandemforactual.ui.generated.resources.debt_terms_summary_minimum
import app.tandemforactual.ui.generated.resources.debt_terms_summary_paid_in_full
import app.tandemforactual.ui.generated.resources.planning_keep_private
import app.tandemforactual.ui.generated.resources.planning_keep_private_detail
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun DebtTermsIntro() {
    Text(
        stringResource(Res.string.debt_terms_intro),
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
    )
}

private fun submitDebtTerms(
    form: DebtTermsForm,
    id: String,
    accountId: String,
    onProblem: (StringResource?) -> Unit,
    onSave: (DebtTerms) -> Unit,
) {
    val result = form.toTerms(id, accountId)
    onProblem((result.exceptionOrNull() as? DebtTermsProblem)?.text)
    result.getOrNull()?.let(onSave)
}

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun DebtTermsSheet(
    account: LiveAccountSummary?,
    terms: DebtTerms?,
    settings: BudgetDisplaySettings?,
    categories: List<LiveCategorySummary>,
    restore: SheetRestore = SheetRestore.None,
    onSave: (DebtTerms) -> Unit,
    onDismiss: () -> Unit,
) {
    val fresh = DebtTermsForm.of(terms, account?.kind)
    val formSaver = DebtTermsFormSaver.forBudget(restore.budgetId)
    var form by rememberSaveable(account?.id, restore.count, saver = formSaver) { mutableStateOf(fresh) }
    val started = rememberSaveable(account?.id, restore.count, saver = formSaver) { mutableStateOf(fresh) }
    DropWhenSourceChanged(account != null, restore, started.value, fresh)
    var choosingCategory by rememberSaveable { mutableStateOf(false) }
    var error by remember(account) { mutableStateOf<StringResource?>(null) }
    val close = rememberFormDiscardGuard(account?.id to restore.count, listOf(form), saved = true, onDiscard = onDismiss)
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = account != null, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(maskedName(account?.name.orEmpty()), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.debt_terms_save),
                        enabled = restore.recordsRead,
                        onClick = {
                            if (account != null && keypad.commit()) {
                                submitDebtTerms(form, terms?.id ?: Uuid.random().toString(), account.id, { error = it }, onSave)
                            }
                        },
                    )
                },
            ) {
                ChangedElsewhereNotice(restore)
                DebtTermsIntro()
                DebtKindPills(form.kind, form.paysInFull, { form = form.copy(kind = it) }, { form = form.copy(paysInFull = it) })
                PaymentTermsFields(form, settings) { form = it }
                if (form.kind == DebtKind.CARD) {
                    CardTermsFields(form, settings, categories.firstOrNull { it.id == form.debtCategoryId }?.name, { form = it }) {
                        choosingCategory = true
                    }
                }
                ToggleRow(
                    stringResource(Res.string.planning_keep_private),
                    stringResource(Res.string.planning_keep_private_detail),
                    form.keepPrivate,
                ) { form = form.copy(keepPrivate = it) }
                error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            }
        }
    }
    CategoryChoiceDialog(choosingCategory, categories, onDismiss = { choosingCategory = false }) {
        form = form.copy(debtCategoryId = it)
        choosingCategory = false
    }
}

@Composable
private fun PaymentTermsFields(
    form: DebtTermsForm,
    settings: BudgetDisplaySettings?,
    onChange: (DebtTermsForm) -> Unit,
) {
    FormNumberField(
        "debt.apr",
        stringResource(Res.string.debt_terms_apr),
        percentSpec(),
        form.apr,
        { onChange(form.copy(apr = it)) },
        optional = true,
    )
    FormNumberField(
        "debt.minimum",
        stringResource(Res.string.debt_terms_minimum_payment),
        budgetMoneySpec(settings),
        form.minimum,
        { onChange(form.copy(minimum = it)) },
        optional = true,
    )
    FormNumberField(
        "debt.dueDay",
        stringResource(Res.string.debt_terms_due_day),
        wholeSpec(MAX_SHORT_NUMBER_DIGITS),
        form.dueDay,
        { onChange(form.copy(dueDay = it)) },
        placeholder = stringResource(Res.string.debt_terms_day_placeholder),
        optional = true,
    )
}

@Composable
private fun CardTermsFields(
    form: DebtTermsForm,
    settings: BudgetDisplaySettings?,
    debtCategory: String?,
    onChange: (DebtTermsForm) -> Unit,
    onPickCategory: () -> Unit,
) {
    FormNumberField(
        "debt.closeDay",
        stringResource(Res.string.debt_terms_statement_close_day),
        wholeSpec(MAX_SHORT_NUMBER_DIGITS),
        form.closeDay,
        { onChange(form.copy(closeDay = it)) },
        placeholder = stringResource(Res.string.debt_terms_day_placeholder),
        optional = true,
    )
    FormNumberField(
        "debt.limit",
        stringResource(Res.string.debt_terms_credit_limit),
        budgetMoneySpec(settings),
        form.limit,
        { onChange(form.copy(limit = it)) },
        optional = true,
    )
    ListRow(
        stringResource(Res.string.debt_terms_debt_category),
        debtCategory ?: stringResource(Res.string.debt_terms_debt_category_none),
        leading = RowLeading.Icon(Lucide.PiggyBank),
        onClick = onPickCategory,
    )
}

/** The kind of debt an account's type suggests, for terms not yet saved. */
internal fun AccountKind?.debtKind(): DebtKind =
    when {
        this == AccountKind.CREDIT_CARD -> DebtKind.CARD
        this?.owesMoney == true -> DebtKind.LOAN
        else -> DebtKind.UNSPECIFIED
    }

/** The pieces of the one-line summary of saved terms; empty when there are none. */
internal fun debtTermsSummaryParts(
    terms: DebtTerms?,
    money: (Long) -> String,
): List<UiText> =
    listOfNotNull(
        terms?.aprBasisPoints?.let { uiText(Res.string.debt_terms_summary_apr, formatRateBasisPoints(it)) },
        terms?.minimumPaymentMinor?.let { uiText(Res.string.debt_terms_summary_minimum, money(it)) },
        terms?.dueDay?.let { uiText(Res.string.debt_terms_summary_due, it) },
        uiText(Res.string.debt_terms_summary_paid_in_full).takeIf { terms?.paysInFull == true },
    )

/** One line about the saved terms for the account's options, or what to add when there are none. */
@Composable
internal fun debtTermsSummary(
    terms: DebtTerms?,
    money: (Long) -> String,
): String {
    val parts = debtTermsSummaryParts(terms, money)
    if (parts.isEmpty()) return stringResource(Res.string.debt_terms_summary_empty)
    return parts.map { it.resolve() }.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

/** Whether the account is a card, a loan or not a debt, and for cards whether it is paid in full. */
@Composable
private fun DebtKindPills(
    kind: DebtKind,
    paysInFull: Boolean,
    onKindChange: (DebtKind) -> Unit,
    onPaysInFullChange: (Boolean) -> Unit,
) {
    WrappingFilterPills(
        listOf(
            DebtKind.CARD to stringResource(Res.string.account_kind_credit_card),
            DebtKind.LOAN to stringResource(Res.string.account_kind_loan),
            DebtKind.NOT_DEBT to stringResource(Res.string.debt_terms_not_debt),
        ),
        kind,
        onKindChange,
    )
    if (kind == DebtKind.CARD) {
        WrappingFilterPills(
            listOf(
                false to stringResource(Res.string.debt_terms_carry_balance),
                true to stringResource(Res.string.debt_terms_pay_in_full),
            ),
            paysInFull,
            onPaysInFullChange,
        )
    }
}
