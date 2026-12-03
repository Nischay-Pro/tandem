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
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.debt_terms_intro
import app.tandemforactual.ui.generated.resources.debt_terms_save
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun DebtTermsSheet(
    account: LiveAccountSummary?,
    terms: DebtTerms?,
    settings: BudgetDisplaySettings?,
    onSave: (DebtTerms) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = tandemPalette
    var apr by remember(account) { mutableStateOf(terms?.aprBasisPoints?.let { formatRateBasisPoints(it).removeSuffix("%") }.orEmpty()) }
    var minimum by remember(account) { mutableStateOf(terms?.minimumPaymentMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    var dueDay by remember(account) { mutableStateOf(terms?.dueDay?.toString().orEmpty()) }
    var closeDay by remember(account) { mutableStateOf(terms?.statementCloseDay?.toString().orEmpty()) }
    var limit by remember(account) { mutableStateOf(terms?.creditLimitMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    var kind by remember(account) { mutableStateOf(terms?.kind?.takeUnless { it == DebtKind.UNSPECIFIED } ?: account?.kind.debtKind()) }
    var paysInFull by remember(account) { mutableStateOf(terms?.paysInFull == true) }
    var keepPrivate by remember(account) { mutableStateOf(terms?.shared != true) }
    var error by remember(account) { mutableStateOf<String?>(null) }
    TandemTaskSheet(visible = account != null, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            header = {
                TandemModalHeader(account?.name.orEmpty(), onClose = onDismiss)
            },
            actions = {
                TandemActionButton(stringResource(Res.string.debt_terms_save), TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth()) {
                    if (account == null) return@TandemActionButton
                    val form = DebtTermsForm(apr, minimum, dueDay, closeDay, limit, kind, paysInFull, keepPrivate)
                    val result = form.toTerms(terms?.id ?: Uuid.random().toString(), account.id, settings)
                    error = result.exceptionOrNull()?.message
                    result.getOrNull()?.let(onSave)
                }
            },
        ) {
            Text(
                stringResource(Res.string.debt_terms_intro),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
            DebtKindPills(kind, paysInFull, { kind = it }, { paysInFull = it })
            TextFieldCard(
                "APR (%)",
                apr,
                { apr = it.take(6) },
                TextFieldOptions(placeholder = "19.99", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)),
            )
            TextFieldCard("Minimum payment", minimum, { minimum = it }, settings.amountOptions())
            TextFieldCard(
                "Due day of the month",
                dueDay,
                { dueDay = it.filter(Char::isDigit).take(2) },
                TextFieldOptions(placeholder = "12", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
            )
            if (kind == DebtKind.CARD) {
                TextFieldCard(
                    "Statement closes on day",
                    closeDay,
                    { closeDay = it.filter(Char::isDigit).take(2) },
                    TextFieldOptions(placeholder = "24", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
                )
                TextFieldCard("Credit limit", limit, { limit = it }, settings.amountOptions())
            }
            ToggleRow("Keep private", "Stays on this device. Others on this budget won’t see it.", keepPrivate) { keepPrivate = it }
            error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
        }
    }
}

/** The kind of debt an account's type suggests, for terms not yet saved. */
internal fun AccountKind?.debtKind(): DebtKind =
    when {
        this == AccountKind.CREDIT_CARD -> DebtKind.CARD
        this?.owesMoney == true -> DebtKind.LOAN
        else -> DebtKind.UNSPECIFIED
    }

/** One line about the saved terms for the account's options, or what to add when there are none. */
internal fun debtTermsSummary(
    terms: DebtTerms?,
    money: (Long) -> String,
): String {
    val parts =
        listOfNotNull(
            terms?.aprBasisPoints?.let { "${formatRateBasisPoints(it)} APR" },
            terms?.minimumPaymentMinor?.let { "${money(it)} minimum" },
            terms?.dueDay?.let { "due on day $it" },
            "paid in full each month".takeIf { terms?.paysInFull == true },
        )
    if (parts.isEmpty()) return "Add the APR, minimum payment and due day"
    return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

/** Whether the account is a card, a loan or not a debt, and for cards whether it is paid in full. */
@Composable
private fun DebtKindPills(
    kind: DebtKind,
    paysInFull: Boolean,
    onKindChange: (DebtKind) -> Unit,
    onPaysInFullChange: (Boolean) -> Unit,
) {
    FilterPills(
        listOf(DebtKind.CARD to "Credit card", DebtKind.LOAN to "Loan", DebtKind.NOT_DEBT to "Not a debt"),
        kind,
        onKindChange,
    )
    if (kind == DebtKind.CARD) {
        FilterPills(
            listOf(false to "I carry a balance", true to "I pay it in full each month"),
            paysInFull,
            onPaysInFullChange,
        )
    }
}
