@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.countedName
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow_optional
import app.tandemforactual.ui.generated.resources.accounts_loan_interest
import app.tandemforactual.ui.generated.resources.accounts_loan_paid_from
import app.tandemforactual.ui.generated.resources.accounts_loan_payment_explainer
import app.tandemforactual.ui.generated.resources.accounts_loan_principal
import app.tandemforactual.ui.generated.resources.loan_payment_partly_recorded
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Percent
import com.composables.icons.lucide.ShieldCheck
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LoanPaymentAmounts(
    state: AppState,
    payment: LoanPayment,
    escrowText: String,
    editable: Boolean,
    onEscrowChange: (String) -> Unit,
) {
    PaymentRow(stringResource(Res.string.accounts_loan_principal), state.maskedCurrency(payment.principalMinor), Lucide.Landmark)
    PaymentRow(stringResource(Res.string.accounts_loan_interest), state.maskedCurrency(payment.interestMinor), Lucide.Percent)
    if (editable) {
        AmountTextField(
            state.budgetDisplaySettings,
            "loan.escrow",
            stringResource(Res.string.accounts_loan_escrow_optional),
            escrowText,
            onEscrowChange,
            placeholder = state.formatCurrency(0),
        )
    } else {
        PaymentRow(stringResource(Res.string.accounts_loan_escrow), state.maskedCurrency(payment.escrowMinor), Lucide.ShieldCheck)
    }
}

@Composable
internal fun PaidFromRow(
    mobileSession: TandemMobileSession,
    budgetId: String,
    sourceId: String,
    sources: List<Pair<String, String>>,
) {
    val name = sources.firstOrNull { it.first == sourceId }?.second.orEmpty()
    PaymentRow(
        stringResource(Res.string.accounts_loan_paid_from),
        countedName(name, mobileSession, budgetId, UsageSubject.ACCOUNT, sourceId),
        ConceptIcons.account,
    )
}

@Composable
internal fun LoanExplanation(
    mobileSession: TandemMobileSession,
    budgetId: String,
    loan: LiveAccountSummary,
    partlyRecorded: Boolean,
) {
    val name = countedName(loan.name, mobileSession, budgetId, UsageSubject.ACCOUNT, loan.id)
    BodyText(stringResource(Res.string.accounts_loan_payment_explainer, name))
    if (partlyRecorded) {
        InlineMessage(stringResource(Res.string.loan_payment_partly_recorded, name), InlineMessageKind.WARNING)
    }
}
