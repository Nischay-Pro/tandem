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
import app.tandemforactual.ui.core.format.monthLabel
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.core.ui.saved
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.inputs.FilterPills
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
import app.tandemforactual.ui.generated.resources.planning_debt_extra_each_month
import app.tandemforactual.ui.generated.resources.planning_debt_note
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

    fun termsFor(account: LiveAccountSummary) = terms.firstOrNull { it.accountId == account.id }
    val debts = liveAccounts.filter { !it.closed && (it.balanceMinor ?: 0) < 0 && termsFor(it)?.kind != DebtKind.NOT_DEBT }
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
                EmptyStateCard("No debts to plan", "Accounts with a balance owed, like credit cards and loans, appear here.")
            } else {
                EmptyStateCard("Add your debt details", "Enter each debt’s APR and minimum payment to see when you’ll be debt-free.")
                YourDebts(debts, ::termsFor, state) { editors.debtAccount = it }
            }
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
    val target = maxOf(ONE_WHOLE_UNIT, minimumTotalMinor / 10)
    val unit =
        generateSequence(1L) { it * 10 }
            .takeWhile { it <= target }
            .flatMap { sequenceOf(it, it * 2, it * 5) }
            .filter { it in ONE_WHOLE_UNIT..target }
            .max()
    return listOf(0L, 1L, 2L, 5L, 10L, 20L).map { it * unit }
}

private const val ONE_WHOLE_UNIT = 100L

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
    AreaChart(
        values,
        "Total owed each month until debt-free",
        selected = scrub,
        accessibilityPointDescription = { index ->
            if (index == 0) {
                "Today, ${state.maskedCurrency(currentBalance)}"
            } else {
                "Owed after ${monthLabel(today, index)}, ${state.maskedCurrency(plan.balances[index - 1])}"
            }
        },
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
        listOf(PayoffStrategy.AVALANCHE to "Highest interest first", PayoffStrategy.SNOWBALL to "Smallest balance first"),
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
        FilterPills(extraSteps.map { it to if (it == 0L) "None" else "+${state.formatCurrency(it)}" }, extra, onExtraChange)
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
                point == null -> "Debt-free by"
                scrub == 0 -> dateLabels.today
                else -> "Owed after ${monthLabel(scrub!!)}"
            },
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            when {
                point != null -> state.maskedCurrency(point)
                plan == null -> "Not with these payments"
                plan.months == 0 -> "Already debt-free"
                else -> monthLabel(plan.months)
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
        )
        Text(
            when {
                plan == null -> "The payments don’t cover the interest. Add more each month."
                else -> "${plan.months} months · ${state.maskedCurrency(plan.totalInterestMinor)} interest"
            },
            color = if (plan == null) palette.negative else palette.muted,
            fontSize = TandemTypography.compactBody,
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
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        val saved = minimumsOnly?.let { it.totalInterestMinor - plan.totalInterestMinor }
        StatTile(
            if (saved != null) "Interest saved" else "Minimums alone",
            saved?.let(state::maskedCurrency) ?: "Never paid off",
            if (saved != null) "vs minimums only" else "They don’t cover the interest",
            Modifier.weight(1f),
        )
        if (debtCount > 1) {
            val compare = other?.let { plan.totalInterestMinor - it.totalInterestMinor }
            StatTile(
                if (strategy == PayoffStrategy.AVALANCHE) "Smallest first" else "Highest APR first",
                other?.let { "${it.months} months" } ?: "—",
                compare?.let { if (it <= 0) "costs ${state.maskedCurrency(-it)} more" else "saves ${state.maskedCurrency(it)}" }
                    ?: "",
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
        "Payoff order",
        if (strategy ==
            PayoffStrategy.AVALANCHE
        ) {
            "Extra goes to the highest APR"
        } else {
            "Extra goes to the smallest balance"
        },
    ) {
        plan.order.forEachIndexed { index, id ->
            if (index > 0) DividerLine()
            val account = debts.first { it.id == id }
            val term = terms.first { it.accountId == id }
            ListRow(
                "${index + 1}. ${account.name}",
                "${formatRateBasisPoints(term.aprBasisPoints!!)} APR · ${state.maskedCurrency(term.minimumPaymentMinor!!)} minimum",
                "Paid off ${monthLabel(plan.payoffMonth.getValue(id))}",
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
    SectionCard("Your debts", "Tap one to set its type, APR and minimum") {
        debts.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val terms = termsFor(account)
            val owed = -(account.balanceMinor ?: 0)
            val apr = terms?.aprBasisPoints
            val minimum = terms?.minimumPaymentMinor
            val kind =
                when (terms?.kind) {
                    DebtKind.CARD -> "Card"
                    DebtKind.LOAN -> "Loan"
                    else -> null
                }
            val detail =
                when {
                    terms?.paysInFull == true -> "Paid in full each month · no interest"
                    apr != null && minimum != null -> "${formatRateBasisPoints(apr)} APR · ${state.maskedCurrency(minimum)} minimum"
                    apr != null -> "${formatRateBasisPoints(apr)} APR · add the minimum"
                    else -> "Add the APR and minimum payment"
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
                        "Minimum only: ${it.months} months and ${state.maskedCurrency(
                            it.totalInterestMinor,
                        )} in interest. Paying the full statement each month costs no interest."
                    } ?: "The minimum doesn’t cover the interest. Paying more than the minimum is the only way down.",
                    Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
                    color = if (estimate == null) tandemPalette.negative else tandemPalette.muted,
                    fontSize = TandemTypography.label,
                )
            }
        }
    }
}
