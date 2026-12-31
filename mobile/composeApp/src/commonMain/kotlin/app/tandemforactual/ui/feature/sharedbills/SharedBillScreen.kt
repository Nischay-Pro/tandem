@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.ui.core.format.formatMonthName
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.core.ui.recentMonths
import app.tandemforactual.ui.core.ui.rememberSharedBillPayments
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_bill_unavailable
import app.tandemforactual.ui.generated.resources.shared_bills_bill_unavailable_detail
import app.tandemforactual.ui.generated.resources.shared_bills_cancel
import app.tandemforactual.ui.generated.resources.shared_bills_dot_missing
import app.tandemforactual.ui.generated.resources.shared_bills_dot_not_due
import app.tandemforactual.ui.generated.resources.shared_bills_dot_not_tracked
import app.tandemforactual.ui.generated.resources.shared_bills_dot_paid
import app.tandemforactual.ui.generated.resources.shared_bills_dot_partly_paid
import app.tandemforactual.ui.generated.resources.shared_bills_history_detail
import app.tandemforactual.ui.generated.resources.shared_bills_month_state
import app.tandemforactual.ui.generated.resources.shared_bills_none_tagged
import app.tandemforactual.ui.generated.resources.shared_bills_paid_streak
import app.tandemforactual.ui.generated.resources.shared_bills_paid_through
import app.tandemforactual.ui.generated.resources.shared_bills_pays_every
import app.tandemforactual.ui.generated.resources.shared_bills_recent_payments
import app.tandemforactual.ui.generated.resources.shared_bills_recent_payments_detail
import app.tandemforactual.ui.generated.resources.shared_bills_remove
import app.tandemforactual.ui.generated.resources.shared_bills_remove_payment_message
import app.tandemforactual.ui.generated.resources.shared_bills_remove_payment_title
import app.tandemforactual.ui.generated.resources.shared_bills_share_a_month
import app.tandemforactual.ui.generated.resources.shared_bills_update_failed
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One shared bill: each person's last six months, their streak, and the rules that tag their payments. */
@Composable
internal fun SharedBillScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
) {
    val bill = mobileSession.planning.sharedBills.firstOrNull { it.id == state.selectedSharedBillId }
    if (bill == null) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.shared_bills_bill_unavailable),
                stringResource(Res.string.shared_bills_bill_unavailable_detail),
            )
        }
        return
    }
    val payments = rememberSharedBillPayments(state, mobileSession, bill).orEmpty()
    val today = platformTodayIsoDate()
    val months = recentMonths(today)
    var message by remember { mutableStateOf<Pair<String, InlineMessageKind>?>(null) }
    var removing by remember { mutableStateOf<TaggedPayment?>(null) }
    val scope = rememberCoroutineScope()
    val updateFailed = stringResource(Res.string.shared_bills_update_failed)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        message?.let { (text, kind) -> InlineMessage(text, kind, onDismiss = { message = null }) }
        SectionCard(maskedName(bill.name), pluralStringResource(Res.plurals.shared_bills_history_detail, months.size, months.size)) {
            bill.members.forEachIndexed { index, member ->
                if (index > 0) DividerLine()
                MemberHistory(bill, member, payments, months, today, { state.maskedCurrency(it) }) {
                    state.selectedSharedBillMemberTag = member.tag
                    navigation.open(AppRoute.SHARED_BILL_PAYMENT)
                }
            }
        }
        SuggestedPayments(state, mobileSession, bill, liveTransactions)
        RecentPayments(
            payments.take(RECENT_PAYMENTS_SHOWN),
            { state.maskedCurrency(it) },
            onRemove = if (state.readOnlyMode) null else ({ removing = it }),
        )
        TaggingRulesCard(state, mobileSession, bill, { message = it }) { navigation.open(AppRoute.SHARED_BILL_EDIT) }
    }
    removing?.let { payment ->
        RemovePaymentDialog(bill, payment, mobileSession.isSavingTransaction, onDismiss = { removing = null }) {
            scope.launch {
                val local = localPaymentId(payment, liveTransactions)
                val removed =
                    mobileSession.finishing(state.selectedBudgetId) { mobileSession.untagPayment(state, bill, payment, local) }
                if (!removed) {
                    message =
                        (mobileSession.transactionWriteMessage?.load(state.namesHidden) ?: updateFailed) to InlineMessageKind.ERROR
                }
                removing = null
            }
        }
    }
}

@Composable
internal fun RemovePaymentDialog(
    bill: SharedBill,
    payment: TaggedPayment,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.shared_bills_remove_payment_title, maskedName(bill.name)),
        message = stringResource(Res.string.shared_bills_remove_payment_message),
        confirmLabel = stringResource(Res.string.shared_bills_remove),
        dismissLabel = stringResource(Res.string.shared_bills_cancel),
        enabled = !saving,
        dismissEnabled = !saving,
        content = { if (LocalMaskNames.current) BodyText(formatLiveDate(payment.date)) },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun MemberHistory(
    bill: SharedBill,
    member: SharedBillMember,
    payments: List<TaggedPayment>,
    months: List<String>,
    today: String,
    money: (Long) -> String,
    onClick: () -> Unit,
) {
    val streak = SharedBills.streak(bill, member, payments, months, today)
    val current = SharedBills.month(bill, payments, months.last(), today).first { it.member == member }
    val ahead = SharedBills.paidThrough(bill, member, payments, today)?.takeIf { it > today.take(7) }
    val aheadMonth = ahead?.let { formatShortMonth(it.take(4).toInt(), it.drop(5).toInt()) }
    val summary =
        listOfNotNull(
            when {
                aheadMonth != null -> stringResource(Res.string.shared_bills_paid_through, aheadMonth)
                streak > 1 -> pluralStringResource(Res.plurals.shared_bills_paid_streak, streak, streak)
                else -> stringResource(Res.string.shared_bills_share_a_month, money(member.shareMinor))
            },
            member.everyMonths.takeIf { it > 1 }?.let { pluralStringResource(Res.plurals.shared_bills_pays_every, it, it) },
        ).joinToString(" · ")
    ListRow(
        title = member.name,
        leading = RowLeading.None,
        onClick = onClick,
        trailingContent = { ShareStateBadge(current, money) },
        subtitleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(
                    summary,
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.label,
                    style = tabularTextStyle,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                    months.forEach { month ->
                        val state = SharedBills.month(bill, payments, month, today).first { it.member == member }.state
                        MonthDot(month, state)
                    }
                }
            }
        },
    )
}

@Composable
private fun MonthDot(
    month: String,
    state: ShareState,
) {
    val number = month.drop(5).toInt()
    val label = formatShortMonthName(number)
    val description = stringResource(Res.string.shared_bills_month_state, formatMonthName(number), stringResource(state.dotLabel()))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.semantics(
                mergeDescendants = true,
            ) { contentDescription = description },
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(shareStateColor(state)))
        Text(label, color = tandemPalette.muted, fontSize = TandemTypography.micro)
    }
}

private fun ShareState.dotLabel(): StringResource =
    when (this) {
        ShareState.PAID -> Res.string.shared_bills_dot_paid
        ShareState.PARTLY_PAID -> Res.string.shared_bills_dot_partly_paid
        ShareState.NOT_YET_DUE -> Res.string.shared_bills_dot_not_due
        ShareState.MISSING -> Res.string.shared_bills_dot_missing
        ShareState.NOT_TRACKED -> Res.string.shared_bills_dot_not_tracked
    }

@Composable
private fun RecentPayments(
    payments: List<TaggedPayment>,
    money: (Long) -> String,
    onRemove: ((TaggedPayment) -> Unit)?,
) {
    SectionCard(
        stringResource(Res.string.shared_bills_recent_payments),
        stringResource(if (payments.isEmpty()) Res.string.shared_bills_none_tagged else Res.string.shared_bills_recent_payments_detail),
    ) {
        payments.forEachIndexed { index, payment ->
            if (index > 0) DividerLine()
            ListRow(
                leading = RowLeading.None,
                title = money(payment.amountMinor),
                subtitle =
                    listOfNotNull(
                        formatLiveDate(payment.date),
                        payment.notes
                            .trim()
                            .ifEmpty { null }
                            ?.let { maskedName(it) },
                    ).joinToString(" · "),
                options = ListRowOptions(showChevron = false, titleIsAmount = true),
                onClick = onRemove?.let { remove -> { remove(payment) } },
            )
        }
    }
}

private const val RECENT_PAYMENTS_SHOWN = 8
