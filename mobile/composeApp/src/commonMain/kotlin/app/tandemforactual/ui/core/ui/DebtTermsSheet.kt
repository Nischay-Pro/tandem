@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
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
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_credit_card
import app.tandemforactual.ui.generated.resources.account_kind_loan
import app.tandemforactual.ui.generated.resources.debt_terms_apr
import app.tandemforactual.ui.generated.resources.debt_terms_carry_balance
import app.tandemforactual.ui.generated.resources.debt_terms_credit_limit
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
    settings: BudgetDisplaySettings?,
    onProblem: (StringResource?) -> Unit,
    onSave: (DebtTerms) -> Unit,
) {
    val result = form.toTerms(id, accountId, settings)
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
    onSave: (DebtTerms) -> Unit,
    onDismiss: () -> Unit,
) {
    var apr by remember(account) { mutableStateOf(terms?.aprBasisPoints?.let { formatRateBasisPoints(it).removeSuffix("%") }.orEmpty()) }
    var minimum by remember(account) { mutableStateOf(terms?.minimumPaymentMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    var dueDay by remember(account) { mutableStateOf(terms?.dueDay?.toString().orEmpty()) }
    var closeDay by remember(account) { mutableStateOf(terms?.statementCloseDay?.toString().orEmpty()) }
    var limit by remember(account) { mutableStateOf(terms?.creditLimitMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    var kind by remember(account) { mutableStateOf(terms?.kind?.takeUnless { it == DebtKind.UNSPECIFIED } ?: account?.kind.debtKind()) }
    var paysInFull by remember(account) { mutableStateOf(terms?.paysInFull == true) }
    var keepPrivate by remember(account) { mutableStateOf(terms?.shared != true) }
    var debtCategoryId by remember(account) { mutableStateOf(terms?.debtCategoryId) }
    var choosingCategory by remember { mutableStateOf(false) }
    var error by remember(account) { mutableStateOf<StringResource?>(null) }
    val fields = listOf(apr, minimum, dueDay, closeDay, limit, kind, paysInFull, keepPrivate, debtCategoryId)
    val close = rememberFormDiscardGuard(account, fields, onDiscard = onDismiss)
    TandemTaskSheet(visible = account != null, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(account?.name.orEmpty(), onClose = close) },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.debt_terms_save),
                    onClick = {
                        if (account != null) {
                            val form = DebtTermsForm(apr, minimum, dueDay, closeDay, limit, kind, paysInFull, keepPrivate, debtCategoryId)
                            submitDebtTerms(form, terms?.id ?: Uuid.random().toString(), account.id, settings, { error = it }, onSave)
                        }
                    },
                )
            },
        ) {
            DebtTermsIntro()
            DebtKindPills(kind, paysInFull, { kind = it }, { paysInFull = it })
            PaymentTermsFields(
                PaymentTermsValues(apr, minimum, dueDay),
                settings,
                { apr = it.take(MAX_APR_INPUT_LENGTH) },
                { minimum = it },
            ) { dueDay = it.filter(Char::isDigit).take(2) }
            if (kind == DebtKind.CARD) {
                CardTermsFields(
                    CardTermsValues(closeDay, limit, categories.firstOrNull { it.id == debtCategoryId }?.name),
                    settings,
                    { closeDay = it.filter(Char::isDigit).take(2) },
                    { limit = it },
                ) { choosingCategory = true }
            }
            ToggleRow(
                stringResource(Res.string.planning_keep_private),
                stringResource(Res.string.planning_keep_private_detail),
                keepPrivate,
            ) { keepPrivate = it }
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
    CategoryChoiceDialog(choosingCategory, categories, onDismiss = { choosingCategory = false }) {
        debtCategoryId = it
        choosingCategory = false
    }
}

private class PaymentTermsValues(
    val apr: String,
    val minimum: String,
    val dueDay: String,
)

@Composable
private fun PaymentTermsFields(
    values: PaymentTermsValues,
    settings: BudgetDisplaySettings?,
    onAprChange: (String) -> Unit,
    onMinimumChange: (String) -> Unit,
    onDueDayChange: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.debt_terms_apr),
        values.apr,
        onAprChange,
        TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)),
    )
    TextFieldCard(stringResource(Res.string.debt_terms_minimum_payment), values.minimum, onMinimumChange, settings.debtAmountOptions())
    TextFieldCard(
        stringResource(Res.string.debt_terms_due_day),
        values.dueDay,
        onDueDayChange,
        TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
    )
}

/** A card's closing day, credit limit and debt category as typed or picked. */
private class CardTermsValues(
    val closeDay: String,
    val limit: String,
    val debtCategory: String?,
)

@Composable
private fun CardTermsFields(
    values: CardTermsValues,
    settings: BudgetDisplaySettings?,
    onCloseDayChange: (String) -> Unit,
    onLimitChange: (String) -> Unit,
    onPickCategory: () -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.debt_terms_statement_close_day),
        values.closeDay,
        onCloseDayChange,
        TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
    )
    TextFieldCard(stringResource(Res.string.debt_terms_credit_limit), values.limit, onLimitChange, settings.debtAmountOptions())
    ListRow(
        stringResource(Res.string.debt_terms_debt_category),
        values.debtCategory ?: stringResource(Res.string.debt_terms_debt_category_none),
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

private fun BudgetDisplaySettings?.debtAmountOptions() = amountOptions().copy(placeholder = "")

private const val MAX_APR_INPUT_LENGTH = 6
