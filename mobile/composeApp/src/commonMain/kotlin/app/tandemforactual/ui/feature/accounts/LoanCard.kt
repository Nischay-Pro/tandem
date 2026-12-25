@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AmortisationRow
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.FormMessageEffect
import app.tandemforactual.ui.core.ui.showCheckLastChange
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_deposit_interest
import app.tandemforactual.ui.generated.resources.accounts_loan
import app.tandemforactual.ui.generated.resources.accounts_loan_detail
import app.tandemforactual.ui.generated.resources.accounts_loan_more_payments
import app.tandemforactual.ui.generated.resources.accounts_loan_never_paid_off
import app.tandemforactual.ui.generated.resources.accounts_loan_paid_off_in
import app.tandemforactual.ui.generated.resources.accounts_loan_paid_off_sooner
import app.tandemforactual.ui.generated.resources.accounts_loan_record_payment
import app.tandemforactual.ui.generated.resources.accounts_loan_record_payment_detail
import app.tandemforactual.ui.generated.resources.accounts_loan_row_split
import app.tandemforactual.ui.generated.resources.loan_payment_finish
import app.tandemforactual.ui.generated.resources.loan_payment_finish_detail
import app.tandemforactual.ui.generated.resources.planning_debt_extra_each_month
import com.composables.icons.lucide.CalendarCheck
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How much sooner a loan is cleared and how much interest is saved when [faster] pays more each month than [base]. */
internal fun extraPaymentSavings(
    base: List<AmortisationRow>,
    faster: List<AmortisationRow>,
): Pair<Int, Long> = (base.size - faster.size) to (base.sumOf { it.interestMinor } - faster.sumOf { it.interestMinor })

/** The month a schedule of [months] payments starting next month ends, as `yyyy-MM`. */
internal fun payoffMonth(
    today: String,
    months: Int,
): String = SpendingInsights.shiftMonth(today.take(MONTH_LENGTH), months)

/** A loan's payoff from its terms, what an extra monthly payment would save, and its next year of payments. */
@Composable
internal fun LoanCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
) {
    val terms = mobileSession.planning.debtTerms.firstOrNull { it.accountId == account.id }
    if (terms?.kind != DebtKind.LOAN) return
    val apr = terms.aprBasisPoints ?: return
    val payment = terms.minimumPaymentMinor ?: return
    val owed = -(account.balanceMinor ?: return)
    RestoreLoanAttempt(state, account.id, mobileSession::showCheckLastChange)
    val pending = PendingLoanPayments.attempt(state.selectedBudgetId, account.id)
    val openSaver = autoSaver<Boolean>().ofState().forBudget(state.selectedBudgetId)
    var paying by state.paneMemory.rememberAcrossPanes("loan-payment-open", account.id, saver = openSaver) { mutableStateOf(false) }
    FormMessageEffect(account.id.takeIf { paying }, mobileSession)
    paymentToRecord(pending, owed, apr, payment)?.let { split ->
        LoanPaymentSheet(paying, account, split, state, mobileSession) { paying = false }
    }
    if (owed <= 0) {
        if (pending != null && !state.readOnlyMode) LoanFinishPaymentCard { paying = true }
        return
    }
    var extraText by rememberSaveable(account.id) { mutableStateOf("") }
    val extra = extraPaymentMinor(state, extraText)
    val base = remember(owed, apr, payment) { PlanningMath.amortisation(owed, apr, payment) }
    val faster = remember(owed, apr, payment, extra) { PlanningMath.amortisation(owed, apr, payment + extra).takeIf { extra > 0 } }
    val money = { minor: Long -> state.maskedCurrency(minor) }
    SectionCard(stringResource(Res.string.accounts_loan), detail = stringResource(Res.string.accounts_loan_detail)) {
        if (base == null) {
            SectionCardBody { InlineMessage(stringResource(Res.string.accounts_loan_never_paid_off), InlineMessageKind.WARNING) }
            return@SectionCard
        }
        val today = platformTodayIsoDate()
        ListRow(
            stringResource(Res.string.accounts_loan_paid_off_in, reportMonthLabel(payoffMonth(today, base.size))),
            pluralStringResource(Res.plurals.accounts_loan_more_payments, base.size, base.size),
            trailing = stringResource(Res.string.accounts_deposit_interest, money(base.sumOf { it.interestMinor })),
            leading = RowLeading.Icon(Lucide.CalendarCheck),
            options = ListRowOptions(showChevron = false),
        )
        if (!state.readOnlyMode) {
            ListRow(
                stringResource(Res.string.accounts_loan_record_payment),
                stringResource(Res.string.accounts_loan_record_payment_detail),
                leading = RowLeading.Icon(Lucide.HandCoins),
                onClick = { paying = true },
            )
        }
        SectionCardBody {
            ExtraPaymentField(state, extraText) { extraText = it }
            faster?.let { extraPaymentSavings(base, it) }?.let { (months, interest) ->
                BodyText(pluralStringResource(Res.plurals.accounts_loan_paid_off_sooner, months, months, money(interest)))
            }
        }
        LoanScheduleRows((faster ?: base).take(SCHEDULE_SHOWN), today, money)
    }
}

@Composable
private fun ExtraPaymentField(
    state: AppState,
    text: String,
    onChange: (String) -> Unit,
) {
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) {
        AmountTextField(
            state.budgetDisplaySettings,
            "loan.extra",
            stringResource(Res.string.planning_debt_extra_each_month),
            text,
            onChange,
            placeholder = state.formatCurrency(0),
        )
        NumberKeypadSlot()
    }
}

@Composable
private fun LoanFinishPaymentCard(onFinish: () -> Unit) {
    SectionCard(stringResource(Res.string.accounts_loan)) {
        ListRow(
            stringResource(Res.string.loan_payment_finish),
            stringResource(Res.string.loan_payment_finish_detail),
            leading = RowLeading.Icon(Lucide.HandCoins),
            onClick = onFinish,
        )
    }
}

@Composable
private fun LoanScheduleRows(
    rows: List<AmortisationRow>,
    today: String,
    money: (Long) -> String,
) {
    rows.forEach { row ->
        DividerLine()
        ListRow(
            reportMonthLabel(payoffMonth(today, row.month)),
            stringResource(Res.string.accounts_loan_row_split, money(row.interestMinor), money(row.principalMinor)),
            trailing = money(row.balanceMinor),
            leading = RowLeading.Icon(Lucide.CalendarDays),
            options = ListRowOptions(showChevron = false),
        )
    }
}

private const val SCHEDULE_SHOWN = 12

private fun paymentToRecord(
    pending: LoanPaymentAttempt?,
    owed: Long,
    apr: Int,
    payment: Long,
): LoanPayment? = pending?.payment ?: loanPayment(owed, apr, payment, 0).takeIf { owed > 0 }

private fun extraPaymentMinor(
    state: AppState,
    text: String,
): Long = state.parseAmountMinorUnits(text)?.coerceAtLeast(0) ?: 0L
