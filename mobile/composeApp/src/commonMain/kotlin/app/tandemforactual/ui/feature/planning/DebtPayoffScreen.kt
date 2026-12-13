@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.DebtInput
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtPlan
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PayoffStrategy
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.monthLabel
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.core.ui.saved
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.cards.StatTileRow
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_debt_add_apr_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_add_details
import app.tandemforactual.ui.generated.resources.planning_debt_add_details_detail
import app.tandemforactual.ui.generated.resources.planning_debt_already_free
import app.tandemforactual.ui.generated.resources.planning_debt_apr_add_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_apr_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_chart
import app.tandemforactual.ui.generated.resources.planning_debt_chart_owed_after
import app.tandemforactual.ui.generated.resources.planning_debt_chart_today
import app.tandemforactual.ui.generated.resources.planning_debt_costs_more
import app.tandemforactual.ui.generated.resources.planning_debt_extra_each_month
import app.tandemforactual.ui.generated.resources.planning_debt_extra_highest_apr
import app.tandemforactual.ui.generated.resources.planning_debt_extra_none
import app.tandemforactual.ui.generated.resources.planning_debt_extra_smallest_balance
import app.tandemforactual.ui.generated.resources.planning_debt_free_by
import app.tandemforactual.ui.generated.resources.planning_debt_highest_apr_first
import app.tandemforactual.ui.generated.resources.planning_debt_highest_interest_first
import app.tandemforactual.ui.generated.resources.planning_debt_interest_saved
import app.tandemforactual.ui.generated.resources.planning_debt_kind_card
import app.tandemforactual.ui.generated.resources.planning_debt_kind_loan
import app.tandemforactual.ui.generated.resources.planning_debt_minimum_only
import app.tandemforactual.ui.generated.resources.planning_debt_minimum_short
import app.tandemforactual.ui.generated.resources.planning_debt_minimums_alone
import app.tandemforactual.ui.generated.resources.planning_debt_minimums_short
import app.tandemforactual.ui.generated.resources.planning_debt_months
import app.tandemforactual.ui.generated.resources.planning_debt_months_interest
import app.tandemforactual.ui.generated.resources.planning_debt_never_paid_off
import app.tandemforactual.ui.generated.resources.planning_debt_none_detail
import app.tandemforactual.ui.generated.resources.planning_debt_none_title
import app.tandemforactual.ui.generated.resources.planning_debt_not_with_payments
import app.tandemforactual.ui.generated.resources.planning_debt_note
import app.tandemforactual.ui.generated.resources.planning_debt_owed_after
import app.tandemforactual.ui.generated.resources.planning_debt_paid_in_full
import app.tandemforactual.ui.generated.resources.planning_debt_paid_off
import app.tandemforactual.ui.generated.resources.planning_debt_payments_short
import app.tandemforactual.ui.generated.resources.planning_debt_payoff_order
import app.tandemforactual.ui.generated.resources.planning_debt_saves
import app.tandemforactual.ui.generated.resources.planning_debt_smallest_balance_first
import app.tandemforactual.ui.generated.resources.planning_debt_smallest_first
import app.tandemforactual.ui.generated.resources.planning_debt_vs_minimums
import app.tandemforactual.ui.generated.resources.planning_debt_your_debts
import app.tandemforactual.ui.generated.resources.planning_debt_your_debts_detail
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Plans paying off every debt with a known APR and minimum, comparing highest-interest-first with smallest-balance-first. */
@Composable
internal fun DebtPayoffScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
) {
    val editors = rememberPlanningEditors(state, mobileSession, month)
    var strategy by rememberSaveable { mutableStateOf(PayoffStrategy.AVALANCHE) }
    var chosenExtra by rememberSaveable { mutableStateOf<Long?>(null) }
    var scrub by remember { mutableStateOf<Int?>(null) }
    val terms = mobileSession.planning.debtTerms
    val converter = mobileSession.budgetCurrencyConverter(state)
    val accounts = remember(liveAccounts, converter) { converter.inBudgetCurrency(liveAccounts) }
    val missingRates = converter.missingRates(liveAccounts.filter { !it.closed && (it.balanceMinor ?: 0) < 0 })

    fun termsFor(account: LiveAccountSummary) = terms.firstOrNull { it.accountId == account.id }
    val debts = accounts.filter { !it.closed && (it.balanceMinor ?: 0) < 0 && termsFor(it)?.kind != DebtKind.NOT_DEBT }
    val paidInFull = debts.filter { termsFor(it)?.paysInFull == true }
    val ready =
        debts.filterNot { it in paidInFull }.mapNotNull { account ->
            val term = termsFor(account)
            val apr = term?.aprBasisPoints
            val minimum = term?.minimumPaymentMinor
            if (apr == null || minimum == null) null else DebtInput(account.id, -(account.balanceMinor ?: 0), apr, minimum)
        }
    val extraSteps = remember(ready) { debtPayoffExtraSteps(ready.sumOf(DebtInput::minimumMinor)) }
    val extra = chosenExtra?.takeIf { it in extraSteps } ?: extraSteps[2]
    val plan = remember(ready, extra, strategy) { PlanningMath.plan(ready, extra, strategy) }
    val other =
        remember(ready, extra, strategy) {
            PlanningMath.plan(ready, extra, if (strategy == PayoffStrategy.AVALANCHE) PayoffStrategy.SNOWBALL else PayoffStrategy.AVALANCHE)
        }
    val minimumsOnly = remember(ready) { PlanningMath.plan(ready, 0, strategy) }
    val today = platformTodayIsoDate()

    if (ready.isEmpty()) {
        PageColumn(verticalSpacing = TandemSpacing.large) {
            if (debts.isEmpty()) {
                EmptyStateCard(
                    stringResource(Res.string.planning_debt_none_title),
                    stringResource(Res.string.planning_debt_none_detail),
                )
            } else {
                EmptyStateCard(
                    stringResource(Res.string.planning_debt_add_details),
                    stringResource(Res.string.planning_debt_add_details_detail),
                )
                YourDebts(debts, ::termsFor, state) { editors.debtAccount = it }
            }
            MissingRatesMessage(missingRates)
        }
        return
    }
    PageColumns(
        primary = {
            val currentBalance = ready.sumOf(DebtInput::balanceMinor)
            DebtPayoffSummary(state, plan, scrub, currentBalance, { monthLabel(today, it) })
            plan?.let { DebtPayoffChart(state, today, currentBalance, it, scrub) { index -> scrub = index } }
            DebtPayoffControls(state, strategy, extraSteps, extra, { strategy = it }, { chosenExtra = it })
            if (plan != null) DebtPayoffComparison(state, plan, other, minimumsOnly, ready.size, strategy)
        },
        secondary = {
            if (plan != null) {
                PayoffOrderCard(state, plan, strategy, debts, terms, { monthLabel(today, it) }) { editors.debtAccount = it }
            }
            YourDebts(debts, ::termsFor, state) { editors.debtAccount = it }
            MissingRatesMessage(missingRates)
            Text(
                stringResource(Res.string.planning_debt_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        },
    )
}

/** Extra-payment choices scaled to the debts' minimums, so they make sense in any currency. */
internal fun debtPayoffExtraSteps(minimumTotalMinor: Long): List<Long> {
    val target = maxOf(HUNDREDTHS_PER_UNIT, minimumTotalMinor / 10)
    val unit =
        generateSequence(1L) { it * 10 }
            .takeWhile { it <= target }
            .flatMap { sequenceOf(it, it * 2, it * 5) }
            .filter { it in HUNDREDTHS_PER_UNIT..target }
            .max()
    return listOf(0L, 1L, 2L, 5L, 10L, 20L).map { it * unit }
}

/** Total owed each month until every debt is paid off, scrubbable to a month. */
@Composable
private fun DebtPayoffChart(
    state: AppState,
    today: String,
    currentBalance: Long,
    plan: DebtPlan,
    scrub: Int?,
    onScrub: (Int?) -> Unit,
) {
    val values = listOf(currentBalance) + plan.balances
    val pointDescriptions =
        listOf(stringResource(Res.string.planning_debt_chart_today, state.maskedCurrency(currentBalance))) +
            plan.balances.mapIndexed { index, balance ->
                stringResource(Res.string.planning_debt_chart_owed_after, monthLabel(today, index + 1), state.maskedCurrency(balance))
            }
    AreaChart(
        values,
        stringResource(Res.string.planning_debt_chart),
        selected = scrub,
        accessibilityPointDescription = { index -> pointDescriptions[index] },
        onScrub = onScrub,
    )
}

/** The payoff strategy and the extra amount paid each month. */
@Composable
private fun DebtPayoffControls(
    state: AppState,
    strategy: PayoffStrategy,
    extraSteps: List<Long>,
    extra: Long,
    onStrategyChange: (PayoffStrategy) -> Unit,
    onExtraChange: (Long) -> Unit,
) {
    val palette = tandemPalette
    FilterPills(
        listOf(
            PayoffStrategy.AVALANCHE to stringResource(Res.string.planning_debt_highest_interest_first),
            PayoffStrategy.SNOWBALL to stringResource(Res.string.planning_debt_smallest_balance_first),
        ),
        strategy,
        onStrategyChange,
    )
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(
            stringResource(Res.string.planning_debt_extra_each_month),
            color = palette.muted,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
        )
        val none = stringResource(Res.string.planning_debt_extra_none)
        FilterPills(
            extraSteps.map {
                it to
                    if (it ==
                        0L
                    ) {
                        none
                    } else {
                        "+${state.formatCurrency(it)}"
                    }
            },
            extra,
            onExtraChange,
            amountLabels = true,
        )
    }
}

/** When every debt is paid off, or what is owed at the scrubbed month, with the interest it costs. */
@Composable
private fun DebtPayoffSummary(
    state: AppState,
    plan: DebtPlan?,
    scrub: Int?,
    currentBalance: Long,
    monthLabel: (Int) -> String,
) {
    val palette = tandemPalette
    val dateLabels = transactionDateLabels()
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        val point = plan?.let { debtBalanceAtChartIndex(scrub, currentBalance, it.balances) }
        Text(
            when {
                point == null -> stringResource(Res.string.planning_debt_free_by)
                scrub == 0 -> dateLabels.today
                else -> stringResource(Res.string.planning_debt_owed_after, monthLabel(scrub!!))
            },
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            when {
                point != null -> state.maskedCurrency(point)
                plan == null -> stringResource(Res.string.planning_debt_not_with_payments)
                plan.months == 0 -> stringResource(Res.string.planning_debt_already_free)
                else -> monthLabel(plan.months)
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            when {
                plan == null -> {
                    stringResource(Res.string.planning_debt_payments_short)
                }

                else -> {
                    pluralStringResource(
                        Res.plurals.planning_debt_months_interest,
                        plan.months,
                        plan.months,
                        state.maskedCurrency(plan.totalInterestMinor),
                    )
                }
            },
            color = if (plan == null) palette.negative else palette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
}

internal fun debtBalanceAtChartIndex(
    chartIndex: Int?,
    currentBalance: Long,
    monthlyBalances: List<Long>,
): Long? =
    when {
        chartIndex == 0 -> currentBalance
        chartIndex != null && chartIndex in 1..monthlyBalances.size -> monthlyBalances[chartIndex - 1]
        else -> null
    }

/** Interest saved against paying minimums only, and how the other strategy compares. */
@Composable
private fun DebtPayoffComparison(
    state: AppState,
    plan: DebtPlan,
    other: DebtPlan?,
    minimumsOnly: DebtPlan?,
    debtCount: Int,
    strategy: PayoffStrategy,
) {
    StatTileRow {
        val saved = minimumsOnly?.let { it.totalInterestMinor - plan.totalInterestMinor }
        StatTile(
            stringResource(if (saved != null) Res.string.planning_debt_interest_saved else Res.string.planning_debt_minimums_alone),
            saved?.let(state::maskedCurrency) ?: stringResource(Res.string.planning_debt_never_paid_off),
            stringResource(if (saved != null) Res.string.planning_debt_vs_minimums else Res.string.planning_debt_minimums_short),
            Modifier.weight(1f),
            amount = saved != null,
        )
        if (debtCount > 1) {
            val compare = other?.let { plan.totalInterestMinor - it.totalInterestMinor }
            StatTile(
                stringResource(
                    if (strategy == PayoffStrategy.AVALANCHE) {
                        Res.string.planning_debt_smallest_first
                    } else {
                        Res.string.planning_debt_highest_apr_first
                    },
                ),
                other?.let { pluralStringResource(Res.plurals.planning_debt_months, it.months, it.months) } ?: "—",
                compare?.let {
                    if (it <= 0) {
                        stringResource(Res.string.planning_debt_costs_more, state.maskedCurrency(-it))
                    } else {
                        stringResource(Res.string.planning_debt_saves, state.maskedCurrency(it))
                    }
                } ?: "",
                Modifier.weight(1f),
            )
        }
    }
}

/** The order debts are paid off in, with each one's rate, minimum and payoff month. */
@Composable
private fun PayoffOrderCard(
    state: AppState,
    plan: DebtPlan,
    strategy: PayoffStrategy,
    debts: List<LiveAccountSummary>,
    terms: List<DebtTerms>,
    monthLabel: (Int) -> String,
    onEdit: (LiveAccountSummary) -> Unit,
) {
    SectionCard(
        stringResource(Res.string.planning_debt_payoff_order),
        stringResource(
            if (strategy == PayoffStrategy.AVALANCHE) {
                Res.string.planning_debt_extra_highest_apr
            } else {
                Res.string.planning_debt_extra_smallest_balance
            },
        ),
    ) {
        plan.order.forEachIndexed { index, id ->
            if (index > 0) DividerLine()
            val account = debts.first { it.id == id }
            val term = terms.first { it.accountId == id }
            ListRow(
                "${index + 1}. ${account.name}",
                stringResource(
                    Res.string.planning_debt_apr_minimum,
                    formatRateBasisPoints(term.aprBasisPoints!!),
                    state.maskedCurrency(term.minimumPaymentMinor!!),
                ),
                stringResource(Res.string.planning_debt_paid_off, monthLabel(plan.payoffMonth.getValue(id))),
                leading = RowLeading.Account(account.name),
                onClick = { onEdit(account) },
            )
        }
    }
}

/** Every debt with its rate and minimum in view, tap to edit, and what paying only the minimum on a card costs. */
@Composable
private fun YourDebts(
    debts: List<LiveAccountSummary>,
    termsFor: (LiveAccountSummary) -> DebtTerms?,
    state: AppState,
    onEdit: (LiveAccountSummary) -> Unit,
) {
    SectionCard(stringResource(Res.string.planning_debt_your_debts), stringResource(Res.string.planning_debt_your_debts_detail)) {
        debts.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val terms = termsFor(account)
            val owed = -(account.balanceMinor ?: 0)
            val apr = terms?.aprBasisPoints
            val minimum = terms?.minimumPaymentMinor
            val kind =
                when (terms?.kind) {
                    DebtKind.CARD -> stringResource(Res.string.planning_debt_kind_card)
                    DebtKind.LOAN -> stringResource(Res.string.planning_debt_kind_loan)
                    else -> null
                }
            val detail =
                when {
                    terms?.paysInFull == true -> {
                        stringResource(Res.string.planning_debt_paid_in_full)
                    }

                    apr != null && minimum != null -> {
                        stringResource(Res.string.planning_debt_apr_minimum, formatRateBasisPoints(apr), state.maskedCurrency(minimum))
                    }

                    apr != null -> {
                        stringResource(Res.string.planning_debt_apr_add_minimum, formatRateBasisPoints(apr))
                    }

                    else -> {
                        stringResource(Res.string.planning_debt_add_apr_minimum)
                    }
                }
            ListRow(
                account.name,
                listOfNotNull(
                    kind,
                    detail,
                ).joinToString(" · "),
                state.maskedCurrency(owed),
                leading = RowLeading.Account(account.name),
                onClick = {
                    onEdit(account)
                },
            )
            if (terms?.kind == DebtKind.CARD && terms.paysInFull.not() && apr != null && minimum != null) {
                val estimate = PlanningMath.payoff(owed, apr, minimum)
                Text(
                    estimate?.let {
                        pluralStringResource(
                            Res.plurals.planning_debt_minimum_only,
                            it.months,
                            it.months,
                            state.maskedCurrency(it.totalInterestMinor),
                        )
                    } ?: stringResource(Res.string.planning_debt_minimum_short),
                    Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
                    color = if (estimate == null) tandemPalette.negative else tandemPalette.muted,
                    fontSize = TandemTypography.label,
                    style = tabularTextStyle,
                )
            }
        }
    }
}
