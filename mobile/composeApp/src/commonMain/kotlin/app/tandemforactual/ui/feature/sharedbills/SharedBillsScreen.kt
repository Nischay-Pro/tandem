@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberSharedBillPayments
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_open
import app.tandemforactual.ui.generated.resources.shared_bills_add
import app.tandemforactual.ui.generated.resources.shared_bills_checking_payments
import app.tandemforactual.ui.generated.resources.shared_bills_empty_message
import app.tandemforactual.ui.generated.resources.shared_bills_empty_title
import app.tandemforactual.ui.generated.resources.shared_bills_paid_this_month
import app.tandemforactual.ui.generated.resources.shared_bills_share_amount
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Every shared bill with who has paid their share this month. */
@Composable
internal fun SharedBillsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val bills = mobileSession.planning.sharedBills
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (bills.isEmpty()) {
            EmptyStateCard(
                stringResource(Res.string.shared_bills_empty_title),
                stringResource(Res.string.shared_bills_empty_message),
            )
        }
        bills.sortedBy { it.name.lowercase() }.forEach { bill ->
            SharedBillSummary(state, mobileSession, bill) {
                state.selectedSharedBillId = bill.id
                navigation.open(AppRoute.SHARED_BILL)
            }
        }
        TandemActionButton(
            stringResource(Res.string.shared_bills_add),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            icon = Lucide.Plus,
        ) {
            state.selectedSharedBillId = ""
            navigation.open(AppRoute.SHARED_BILL_EDIT)
        }
    }
}

@Composable
private fun SharedBillSummary(
    state: AppState,
    session: TandemMobileSession,
    bill: SharedBill,
    onOpen: () -> Unit,
) {
    val payments = rememberSharedBillPayments(state, session, bill)
    val today = platformTodayIsoDate()
    val month = payments?.let { SharedBills.month(bill, it, today.take(7), today) }
    val paid = month?.count { it.state == ShareState.PAID }
    SectionCard(
        maskedName(bill.name),
        paid?.let { stringResource(Res.string.shared_bills_paid_this_month, it, bill.members.size) }
            ?: stringResource(Res.string.shared_bills_checking_payments),
        action = stringResource(Res.string.setup_open),
        onClick = onOpen,
    ) {
        LoadingContent(
            LoadState.of(month),
            loading = { SkeletonRows(count = bill.members.size.coerceIn(1, MAX_LOADING_MEMBER_ROWS)) },
        ) { shares ->
            Column {
                shares.forEachIndexed { index, entry ->
                    if (index > 0) DividerLine()
                    ListRow(
                        title = entry.member.name,
                        subtitle = stringResource(Res.string.shared_bills_share_amount, state.maskedCurrency(entry.member.shareMinor)),
                        trailingContent = { ShareStateBadge(entry) { state.maskedCurrency(it) } },
                        onClick = onOpen,
                        leading =
                            RowLeading.Letter(
                                entry.member.name
                                    .take(1)
                                    .uppercase(),
                            ),
                    )
                }
            }
        }
    }
}

private const val MAX_LOADING_MEMBER_ROWS = 4
