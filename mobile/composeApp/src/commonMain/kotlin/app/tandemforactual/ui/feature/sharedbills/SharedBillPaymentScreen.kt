@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.PaymentCandidate
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.transactionSaveFailure
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_cash
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.payment_part_date
import app.tandemforactual.ui.generated.resources.shared_bills_account
import app.tandemforactual.ui.generated.resources.shared_bills_add_account_first
import app.tandemforactual.ui.generated.resources.shared_bills_add_payment
import app.tandemforactual.ui.generated.resources.shared_bills_matches_share
import app.tandemforactual.ui.generated.resources.shared_bills_method_check
import app.tandemforactual.ui.generated.resources.shared_bills_money_in
import app.tandemforactual.ui.generated.resources.shared_bills_money_in_detail
import app.tandemforactual.ui.generated.resources.shared_bills_months_of_share
import app.tandemforactual.ui.generated.resources.shared_bills_nothing_to_tag
import app.tandemforactual.ui.generated.resources.shared_bills_nothing_to_tag_detail
import app.tandemforactual.ui.generated.resources.shared_bills_payment
import app.tandemforactual.ui.generated.resources.shared_bills_payment_detail
import app.tandemforactual.ui.generated.resources.shared_bills_payment_intro
import app.tandemforactual.ui.generated.resources.shared_bills_payment_note
import app.tandemforactual.ui.generated.resources.shared_bills_person_unavailable
import app.tandemforactual.ui.generated.resources.shared_bills_person_unavailable_detail
import app.tandemforactual.ui.generated.resources.shared_bills_source_account
import app.tandemforactual.ui.generated.resources.shared_bills_source_cash
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class PaymentSource { ACCOUNTS, CASH }

/** Tags a payment for one person by hand: one already in an account, or cash and other money that never reached a bank. */
@Composable
internal fun SharedBillPaymentScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    liveAccounts: List<LiveAccountSummary>,
) {
    val bill = mobileSession.planning.sharedBills.firstOrNull { it.id == state.selectedSharedBillId }
    val member = bill?.members?.firstOrNull { it.tag == state.selectedSharedBillMemberTag }
    if (bill == null || member == null) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.shared_bills_person_unavailable),
                stringResource(Res.string.shared_bills_person_unavailable_detail),
            )
        }
        return
    }
    var source by rememberSaveable { mutableStateOf(PaymentSource.ACCOUNTS) }
    val error = mobileSession.transactionWriteMessage?.resolve()
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) {
        PageColumn(verticalSpacing = TandemSpacing.large) {
            InlineMessage(stringResource(Res.string.shared_bills_payment_intro, member.name), InlineMessageKind.INFO)
            WrappingFilterPills(
                listOf(
                    PaymentSource.ACCOUNTS to stringResource(Res.string.shared_bills_source_account),
                    PaymentSource.CASH to stringResource(Res.string.shared_bills_source_cash),
                ),
                source,
                { source = it },
            )
            error?.let { InlineMessage(it, InlineMessageKind.ERROR, onDismiss = { mobileSession.reportTransactionWriteMessage(null) }) }
            when (source) {
                PaymentSource.ACCOUNTS -> PickPayment(state, mobileSession, navigation, bill, member, liveTransactions)
                PaymentSource.CASH -> RecordPayment(state, mobileSession, navigation, bill, member, liveAccounts)
            }
        }
    }
}

@Composable
private fun PickPayment(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    bill: SharedBill,
    member: SharedBillMember,
    liveTransactions: List<TransactionItem>,
) {
    val submit = rememberSubmitOnce()
    val untagged =
        paymentCandidates(liveTransactions).filterNot { TaggedPayment(it.id, it.date, it.amountMinor, it.notes).hasTag(bill.tag) }
    val (likely, others) = untagged.partition { SharedBills.monthsCovered(member, it.amountMinor) != null }
    val rows = likely + others
    val noPayee = stringResource(Res.string.accounts_no_payee)
    SectionCard(
        stringResource(Res.string.shared_bills_money_in),
        stringResource(Res.string.shared_bills_money_in_detail, member.name),
    ) {
        if (rows.isEmpty()) {
            EmptyState(
                stringResource(Res.string.shared_bills_nothing_to_tag),
                stringResource(Res.string.shared_bills_nothing_to_tag_detail),
                Modifier.padding(TandemSpacing.large),
            )
        }
        rows.forEachIndexed { index, payment ->
            if (index > 0) DividerLine()
            ListRow(
                title = if (payment.payee.isBlank()) noPayee else maskedName(payment.payee),
                subtitle = candidateSubtitle(payment, member),
                trailing = state.maskedCurrency(payment.amountMinor),
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
                onClick =
                    if (state.readOnlyMode) {
                        null
                    } else {
                        {
                            val target = state.shareTarget()
                            submit.attempt {
                                if (mobileSession.finishing(
                                        target.budgetId,
                                    ) { _ -> mobileSession.tagPayment(target, bill, member, payment) }
                                ) {
                                    navigation.back()
                                }
                            }
                        }
                    },
            )
        }
    }
}

@Composable
private fun candidateSubtitle(
    payment: PaymentCandidate,
    member: SharedBillMember,
): String {
    val months = SharedBills.monthsCovered(member, payment.amountMinor)
    val fit =
        when (months) {
            null -> null
            1 -> stringResource(Res.string.shared_bills_matches_share)
            else -> pluralStringResource(Res.plurals.shared_bills_months_of_share, months, months)
        }
    return listOfNotNull(
        formatLiveDate(payment.date),
        fit,
        payment.notes
            .trim()
            .ifBlank { null }
            ?.let { maskedName(it) },
    ).joinToString(" · ")
}

@Composable
private fun PaymentAccountChoice(
    accounts: List<LiveAccountSummary>,
    accountId: String,
    onChoose: (String) -> Unit,
) {
    if (accounts.isEmpty()) {
        Text(
            stringResource(Res.string.shared_bills_add_account_first),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
        )
    } else {
        Text(stringResource(Res.string.shared_bills_account), color = tandemPalette.muted, fontSize = TandemTypography.label)
        WrappingFilterPills(accounts.map { it.id to it.name }, accountId, onChoose)
    }
}

@Composable
private fun RecordPayment(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    bill: SharedBill,
    member: SharedBillMember,
    liveAccounts: List<LiveAccountSummary>,
) {
    val settings = state.budgetDisplaySettings
    val accounts = liveAccounts.filter { !it.closed && !it.offBudget }
    var amount by rememberSaveable(member.tag) { mutableStateOf(formatAmount(member.shareMinor, settings)) }
    var date by rememberSaveable { mutableStateOf(platformTodayIsoDate()) }
    var how by rememberSaveable { mutableStateOf("Cash") }
    var accountId by rememberSaveable {
        mutableStateOf(accounts.firstOrNull { it.id == state.lastTransactionAccountId }?.id ?: accounts.firstOrNull()?.id.orEmpty())
    }
    val submit = rememberSubmitOnce()
    val methods =
        listOf(
            "Cash" to stringResource(Res.string.account_kind_cash),
            "Check" to stringResource(Res.string.shared_bills_method_check),
            "Other" to stringResource(Res.string.account_kind_other),
        )
    val note = stringResource(Res.string.shared_bills_payment_note, methods.first { it.first == how }.second, member.name)
    SectionCard(
        stringResource(Res.string.shared_bills_payment),
        stringResource(Res.string.shared_bills_payment_detail, member.name),
    ) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            WrappingFilterPills(
                methods,
                how,
                { how = it },
            )
            AmountTextField(settings, "payment.amount", stringResource(Res.string.budget_amount), amount, { amount = it })
            DateField(
                stringResource(Res.string.payment_part_date),
                date.ifBlank { null },
                stringResource(Res.string.date_picker_choose_date),
            ) { date = it.orEmpty() }
            PaymentAccountChoice(accounts, accountId) { accountId = it }
        }
    }
    val amountMinor = cashPaymentMinor(amount, settings)
    val keypad = currentNumberKeypad()
    TandemActionButton(
        stringResource(Res.string.shared_bills_add_payment),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = accountId.isNotBlank() && (amountMinor != null || keypad.sumWaiting) && date.isNotBlank() && !state.readOnlyMode,
        loading = submit.running || mobileSession.isSavingTransaction,
    ) {
        if (!keypad.commit()) return@TandemActionButton
        val paid = cashPaymentMinor(amount, settings) ?: return@TandemActionButton
        val target = state.shareTarget()
        submit.attempt {
            if (mobileSession.finishing(
                    target.budgetId,
                    notice = { mobileSession.transactionSaveFailure() },
                ) { _ -> mobileSession.recordPayment(target, bill, member, accountId, paid, date, note) }
            ) {
                navigation.back()
            }
        }
    }
}
