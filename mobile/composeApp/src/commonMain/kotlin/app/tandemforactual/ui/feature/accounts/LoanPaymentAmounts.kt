@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow_optional
import app.tandemforactual.ui.generated.resources.accounts_loan_interest
import app.tandemforactual.ui.generated.resources.accounts_loan_principal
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
