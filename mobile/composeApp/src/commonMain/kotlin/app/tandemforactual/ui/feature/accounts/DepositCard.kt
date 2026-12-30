@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.Compounding
import app.tandemforactual.data.planning.DepositMath
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.QUARTER_MONTHS
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.rememberSheetControl
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_deposit
import app.tandemforactual.ui.generated.resources.accounts_deposit_at_maturity
import app.tandemforactual.ui.generated.resources.accounts_deposit_edit
import app.tandemforactual.ui.generated.resources.accounts_deposit_in_a_year
import app.tandemforactual.ui.generated.resources.accounts_deposit_interest
import app.tandemforactual.ui.generated.resources.accounts_deposit_interest_added
import app.tandemforactual.ui.generated.resources.accounts_deposit_quarterly
import app.tandemforactual.ui.generated.resources.accounts_deposit_rate_monthly
import app.tandemforactual.ui.generated.resources.accounts_deposit_rate_quarterly
import app.tandemforactual.ui.generated.resources.accounts_deposit_rate_yearly
import app.tandemforactual.ui.generated.resources.accounts_deposit_set_up
import app.tandemforactual.ui.generated.resources.accounts_deposit_set_up_detail
import app.tandemforactual.ui.generated.resources.backup_interval_monthly
import app.tandemforactual.ui.generated.resources.shared_bills_yearly
import com.composables.icons.lucide.CalendarCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.TrendingUp
import org.jetbrains.compose.resources.stringResource

/** Whole months from [today]'s month to the month of [date], at least one. */
internal fun monthsUntil(
    today: String,
    date: String,
): Int {
    val start = today.take(4).toInt() * MONTHS_PER_YEAR + today.substring(5, 7).toInt()
    val end = date.take(4).toInt() * MONTHS_PER_YEAR + date.substring(5, 7).toInt()
    return (end - start).coerceAtLeast(1)
}

/** Every [every]th month's balance from [growth], always ending with the last, as (months ahead, balance). */
internal fun growthCheckpoints(
    growth: List<Long>,
    every: Int,
): List<Pair<Int, Long>> =
    growth
        .mapIndexedNotNull { index, balance -> (index + 1 to balance).takeIf { (index + 1) % every == 0 || index == growth.lastIndex } }

/** A savings account's deposit terms: what it will hold at maturity and how it grows, or a way to add them. */
@Composable
internal fun DepositCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
) {
    val terms = mobileSession.planning.depositTerms.firstOrNull { it.accountId == account.id }
    val planning = mobileSession.planning
    val control = rememberSheetControl(account.id, state.selectedBudgetId, planning.planningRead)
    val opening = control.opening
    val open = { control.open(null) }
    ClosedWhenSubmitted(state, mobileSession, "deposit-${account.id}", opening::close)
    DepositTermsSheet(opening.editing, account, terms, state, control.restore, onDismiss = opening::close) { saved ->
        val done =
            state.submitting("deposit-${account.id}") {
                when {
                    saved != null -> {
                        mobileSession.finishing(
                            state.selectedBudgetId,
                        ) { budget -> mobileSession.planning.saveDepositTerms(budget, saved) }
                    }

                    terms != null -> {
                        mobileSession.finishing(
                            state.selectedBudgetId,
                        ) { budget -> mobileSession.planning.deleteDepositTerms(budget, terms.id) }
                    }

                    else -> {
                        true
                    }
                }
            }
        if (done) opening.close()
        done
    }
    if (terms == null) {
        if (account.kind != AccountKind.SAVINGS || state.readOnlyMode) return
        SurfaceCard {
            ListRow(
                stringResource(Res.string.accounts_deposit_set_up),
                stringResource(Res.string.accounts_deposit_set_up_detail),
                leading = RowLeading.Icon(Lucide.PiggyBank),
                onClick = open,
            )
        }
        return
    }
    DepositGrowth(state, account, terms, open)
}

@Composable
private fun DepositGrowth(
    state: AppState,
    account: LiveAccountSummary,
    terms: DepositTerms,
    onEdit: () -> Unit,
) {
    val today = platformTodayIsoDate()
    val months = terms.maturesOn?.let { monthsUntil(today, it) } ?: MONTHS_PER_YEAR
    val balance = account.balanceMinor ?: 0L
    val growth = remember(balance, terms, months) { DepositMath.growth(balance, terms, months) }
    val money = { minor: Long -> state.maskedCurrency(minor) }
    val final = growth.lastOrNull() ?: balance
    val added = terms.monthlyContributionMinor * months
    val rateDetail =
        when (terms.compounding) {
            Compounding.MONTHLY -> Res.string.accounts_deposit_rate_monthly
            Compounding.QUARTERLY -> Res.string.accounts_deposit_rate_quarterly
            Compounding.YEARLY -> Res.string.accounts_deposit_rate_yearly
        }
    SectionCard(
        stringResource(Res.string.accounts_deposit),
        detail = stringResource(rateDetail, formatRateBasisPoints(terms.rateBasisPoints)),
    ) {
        ListRow(
            terms.maturesOn?.let { stringResource(Res.string.accounts_deposit_at_maturity, displayTransactionDate(it)) }
                ?: stringResource(Res.string.accounts_deposit_in_a_year),
            if (added > 0) {
                stringResource(Res.string.accounts_deposit_interest_added, money(final - balance - added), money(added))
            } else {
                stringResource(Res.string.accounts_deposit_interest, money(final - balance - added))
            },
            trailing = money(final),
            leading = RowLeading.Icon(Lucide.CalendarCheck),
            options = ListRowOptions(showChevron = false),
        )
        val every = if (months > MONTHS_PER_YEAR * 2) MONTHS_PER_YEAR else QUARTER_MONTHS
        growthCheckpoints(growth, every).takeLast(CHECKPOINTS).forEach { (ahead, value) ->
            DividerLine()
            ListRow(
                reportMonthLabel(SpendingInsights.shiftMonth(today.take(MONTH_LENGTH), ahead)),
                trailing = money(value),
                leading = RowLeading.Icon(Lucide.TrendingUp),
                options = ListRowOptions(showChevron = false),
            )
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.accounts_deposit_edit),
            leading = RowLeading.Icon(Lucide.Pencil),
            onClick = onEdit.takeUnless { state.readOnlyMode },
        )
    }
}

private const val CHECKPOINTS = 8

@Composable
internal fun compoundingLabels(): List<Pair<Compounding, String>> =
    listOf(
        Compounding.MONTHLY to stringResource(Res.string.backup_interval_monthly),
        Compounding.QUARTERLY to stringResource(Res.string.accounts_deposit_quarterly),
        Compounding.YEARLY to stringResource(Res.string.shared_bills_yearly),
    )
