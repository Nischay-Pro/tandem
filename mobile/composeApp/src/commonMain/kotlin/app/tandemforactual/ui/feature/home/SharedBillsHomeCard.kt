@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberSharedBillPayments
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_shared_bills_all_paid
import app.tandemforactual.ui.generated.resources.home_shared_bills_checking
import app.tandemforactual.ui.generated.resources.home_shared_bills_not_due
import app.tandemforactual.ui.generated.resources.home_shared_bills_paid_count
import app.tandemforactual.ui.generated.resources.home_shared_bills_waiting_on
import app.tandemforactual.ui.generated.resources.sync_open_label
import org.jetbrains.compose.resources.stringResource

/** Each shared bill with who still owes this month, opening the bill on tap. */
@Composable
internal fun SharedBillsHomeCard(
    module: HomeModule,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val bills = mobileSession.planning.sharedBills.sortedBy { it.name.lowercase() }
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(Res.string.sync_open_label),
        onClick = { navigation.open(AppRoute.SHARED_BILLS) },
    ) {
        bills.forEachIndexed { index, bill ->
            if (index > 0) DividerLine()
            key(bill.id) {
                SharedBillHomeRow(state, mobileSession, bill) {
                    state.selectedSharedBillId = bill.id
                    navigation.open(AppRoute.SHARED_BILL)
                }
            }
        }
    }
}

@Composable
private fun SharedBillHomeRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    bill: SharedBill,
    onOpen: () -> Unit,
) {
    val payments = rememberSharedBillPayments(state, mobileSession, bill)
    val today = platformTodayIsoDate()
    val month = payments?.let { SharedBills.month(bill, it, today.take(7), today) }
    val waiting = month?.filter { it.state == ShareState.MISSING || it.state == ShareState.PARTLY_PAID }.orEmpty()
    ListRow(
        maskedName(bill.name),
        when {
            month == null -> stringResource(Res.string.home_shared_bills_checking)
            month.all { it.state == ShareState.PAID } -> stringResource(Res.string.home_shared_bills_all_paid)
            waiting.isEmpty() -> stringResource(Res.string.home_shared_bills_not_due)
            else -> stringResource(Res.string.home_shared_bills_waiting_on, waiting.joinToString(", ") { it.member.name })
        },
        month?.let { stringResource(Res.string.home_shared_bills_paid_count, it.count { m -> m.state == ShareState.PAID }, it.size) },
        leading = RowLeading.Icon(HomeModule.SHARED_BILLS.icon()),
        onClick = onOpen,
    )
}
