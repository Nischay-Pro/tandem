@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.DebtInput
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtPlan
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.GoalInput
import app.tandemforactual.data.planning.GoalSplit
import app.tandemforactual.data.planning.GoalTimeline
import app.tandemforactual.data.planning.PayoffStrategy
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.monthLabel
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.selectedSpendingPeriodLabel
import app.tandemforactual.ui.core.state.updatePlanningInputs
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.saved
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.module_savings_goals
import app.tandemforactual.ui.generated.resources.planning_debt_interest_saved
import app.tandemforactual.ui.generated.resources.planning_goals_amount_to_go
import app.tandemforactual.ui.generated.resources.planning_goals_not_yet
import app.tandemforactual.ui.generated.resources.planning_goals_reached
import app.tandemforactual.ui.generated.resources.planning_open_month_first
import app.tandemforactual.ui.generated.resources.planning_what_if_all_debt
import app.tandemforactual.ui.generated.resources.planning_what_if_all_goals
import app.tandemforactual.ui.generated.resources.planning_what_if_debt
import app.tandemforactual.ui.generated.resources.planning_what_if_debt_extra
import app.tandemforactual.ui.generated.resources.planning_what_if_debt_free
import app.tandemforactual.ui.generated.resources.planning_what_if_earned
import app.tandemforactual.ui.generated.resources.planning_what_if_empty_action
import app.tandemforactual.ui.generated.resources.planning_what_if_empty_detail
import app.tandemforactual.ui.generated.resources.planning_what_if_empty_title
import app.tandemforactual.ui.generated.resources.planning_what_if_goals_shared
import app.tandemforactual.ui.generated.resources.planning_what_if_half
import app.tandemforactual.ui.generated.resources.planning_what_if_in_out
import app.tandemforactual.ui.generated.resources.planning_what_if_intro
import app.tandemforactual.ui.generated.resources.planning_what_if_left_over
import app.tandemforactual.ui.generated.resources.planning_what_if_mostly_debt
import app.tandemforactual.ui.generated.resources.planning_what_if_mostly_goals
import app.tandemforactual.ui.generated.resources.planning_what_if_now
import app.tandemforactual.ui.generated.resources.planning_what_if_now_never
import app.tandemforactual.ui.generated.resources.planning_what_if_open_month_detail
import app.tandemforactual.ui.generated.resources.planning_what_if_put_toward
import app.tandemforactual.ui.generated.resources.planning_what_if_spent
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import org.jetbrains.compose.resources.stringResource

private const val MOSTLY_DEBT_PERCENT = 75
private const val HALF_TO_DEBT_PERCENT = 50
private const val MOSTLY_GOALS_PERCENT = 25

/**
 * Tries out changes to monthly income and spending and how the leftover is split, then shows when debts are paid off and
 * each savings goal is reached, next to how things stand today.
 */
@Composable
internal fun WhatIfScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    thisMonth: LiveBudgetMonthSummary?,
    open: (AppRoute) -> Unit,
) {
    if (month == null) {
        OpenMonthFirst()
        return
    }
    val typical = rememberTypicalMonth(state, mobileSession)
    if (typical == null) {
        PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() }
        return
    }
    WhatIfContent(state, mobileSession, liveAccounts, thisMonth, typical, open)
}

@Composable
private fun WhatIfContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    thisMonth: LiveBudgetMonthSummary?,
    typical: TypicalMonth,
    open: (AppRoute) -> Unit,
) {
    val picked = state.planningInputs
    val incomeChange = picked.whatIfIncomeChangeMinor
    val spendingChange = picked.whatIfSpendingChangeMinor
    val toDebt = picked.whatIfToDebtPercent?.toInt() ?: HALF_TO_DEBT_PERCENT
    val income = typical.money.incomeMinor
    val spending = typical.money.spendingMinor
    val leftover = income + incomeChange - (spending + spendingChange)
    val spare = leftover.coerceAtLeast(0)
    val converter = mobileSession.budgetCurrencyConverter(state)
    val accounts = remember(liveAccounts, converter) { converter.inBudgetCurrency(liveAccounts) }
    val debts = whatIfDebts(accounts, mobileSession.planning.debtTerms)
    val goals = mobileSession.planning.savingsGoals
    val effectiveToDebt =
        when {
            debts.isEmpty() -> 0
            goals.isEmpty() -> PERCENT
            else -> toDebt
        }
    val debtExtra = spare * effectiveToDebt / PERCENT
    val goalExtra = spare - debtExtra
    val today = platformTodayIsoDate()

    val basePlan = PlanningMath.plan(debts, 0, PayoffStrategy.AVALANCHE)
    val newPlan = PlanningMath.plan(debts, debtExtra, PayoffStrategy.AVALANCHE)
    PageColumns(
        primary = {
            IntroCard(
                stringResource(Res.string.planning_what_if_intro),
            )
            WhatIfSummary(state, leftover, income, spending, typicalMonthLabel(typical, state.selectedSpendingPeriodLabel(today)).resolve())
            WhatIfControls(
                state = state,
                steps =
                    WhatIfSteps.steps(income, spending, state.budgetDisplaySettings?.currencyCode),
                incomeChange = incomeChange,
                spendingChange = spendingChange,
                toDebt = toDebt,
                showSplit = debts.isNotEmpty() && goals.isNotEmpty(),
                onIncomeChange = { state.updatePlanningInputs { copy(whatIfIncomeChangeMinor = it) } },
                onSpendingChange = { state.updatePlanningInputs { copy(whatIfSpendingChangeMinor = it) } },
                onToDebtChange = { state.updatePlanningInputs { copy(whatIfToDebtPercent = it.toLong()) } },
            )
            MissingRatesMessage(typical.missingRates(converter.missingRates(liveAccounts.filterNot(LiveAccountSummary::closed))))
        },
        secondary = {
            if (debts.isNotEmpty()) WhatIfDebtCard(state, debtExtra, basePlan, newPlan, { monthLabel(today, it) })
            if (goals.isNotEmpty()) WhatIfGoalsCard(state, goals, goalExtra, { it.saved(thisMonth, accounts) }, { monthLabel(today, it) })
            if (debts.isEmpty() && goals.isEmpty()) NothingToPlan(open)
        },
    )
}

/** No debts or savings goals yet, with a way to add debt details. */
@Composable
private fun NothingToPlan(open: (AppRoute) -> Unit) {
    EmptyStateCard(
        stringResource(Res.string.planning_what_if_empty_title),
        stringResource(Res.string.planning_what_if_empty_detail),
        actionLabel = stringResource(Res.string.planning_what_if_empty_action),
        onAction = { open(AppRoute.DEBT_PAYOFF) },
    )
}

@Composable
private fun OpenMonthFirst() {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.planning_open_month_first),
            stringResource(Res.string.planning_what_if_open_month_detail),
        )
    }
}

internal fun whatIfDebts(
    liveAccounts: List<LiveAccountSummary>,
    debtTerms: List<DebtTerms>,
): List<DebtInput> =
    liveAccounts.filter { !it.closed && -(it.balanceMinor ?: 0) > 0 }.mapNotNull { account ->
        val terms =
            debtTerms
                .firstOrNull { it.accountId == account.id }
                ?.takeUnless { it.kind == DebtKind.NOT_DEBT || it.paysInFull }
        val apr = terms?.aprBasisPoints
        val minimum = terms?.minimumPaymentMinor
        if (apr == null || minimum == null) null else DebtInput(account.id, -(account.balanceMinor ?: 0), apr, minimum)
    }

/** What is left over each month after the changes, and the typical month's money in and out. */
@Composable
private fun WhatIfSummary(
    state: AppState,
    leftover: Long,
    income: Long,
    spending: Long,
    source: String,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(stringResource(Res.string.planning_what_if_left_over), color = palette.muted, fontSize = TandemTypography.body)
        Text(
            state.maskedCurrency(leftover),
            color = if (leftover < 0) palette.negative else palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            stringResource(Res.string.planning_what_if_in_out, source, state.maskedCurrency(income), state.maskedCurrency(spending)),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
}

/** The income, spending and debt-or-goals split choices. */
@Composable
private fun WhatIfControls(
    state: AppState,
    steps: List<Long>,
    incomeChange: Long,
    spendingChange: Long,
    toDebt: Int,
    showSplit: Boolean,
    onIncomeChange: (Long) -> Unit,
    onSpendingChange: (Long) -> Unit,
    onToDebtChange: (Int) -> Unit,
) {
    val palette = tandemPalette
    var custom by remember { mutableStateOf<Pair<WhatIfRow, Boolean>?>(null) }
    WhatIfStepRow(
        stringResource(Res.string.planning_what_if_earned),
        state,
        steps,
        incomeChange,
        onIncomeChange,
    ) { custom = WhatIfRow.INCOME to it }
    WhatIfStepRow(
        stringResource(Res.string.planning_what_if_spent),
        state,
        steps,
        spendingChange,
        onSpendingChange,
    ) { custom = WhatIfRow.SPENDING to it }
    if (showSplit) {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(Res.string.planning_what_if_put_toward),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
            )
            WrappingFilterPills(
                listOf(
                    PERCENT to stringResource(Res.string.planning_what_if_all_debt),
                    MOSTLY_DEBT_PERCENT to stringResource(Res.string.planning_what_if_mostly_debt),
                    HALF_TO_DEBT_PERCENT to stringResource(Res.string.planning_what_if_half),
                    MOSTLY_GOALS_PERCENT to stringResource(Res.string.planning_what_if_mostly_goals),
                    0 to stringResource(Res.string.planning_what_if_all_goals),
                ),
                toDebt,
                onToDebtChange,
            )
        }
    }
    WhatIfAmountDialog(state, custom?.second, onDismiss = { custom = null }) { amount ->
        when (custom?.first) {
            WhatIfRow.INCOME -> onIncomeChange(amount)
            WhatIfRow.SPENDING -> onSpendingChange(amount)
            null -> Unit
        }
        custom = null
    }
}

/** The debt-free date now and with the extra payment, plus the interest saved. */
@Composable
private fun WhatIfDebtCard(
    state: AppState,
    debtExtra: Long,
    basePlan: DebtPlan?,
    newPlan: DebtPlan?,
    monthLabel: (Int) -> String,
) {
    SectionCard(
        stringResource(Res.string.planning_what_if_debt),
        stringResource(Res.string.planning_what_if_debt_extra, state.maskedCurrency(debtExtra)),
    ) {
        ListRow(
            stringResource(Res.string.planning_what_if_debt_free),
            basePlan?.let { stringResource(Res.string.planning_what_if_now, monthLabel(it.months)) }
                ?: stringResource(Res.string.planning_what_if_now_never),
            newPlan?.let { monthLabel(it.months) } ?: stringResource(Res.string.planning_goals_not_yet),
            leading = RowLeading.Icon(Lucide.CreditCard),
            options = ListRowOptions(showChevron = false),
        )
        if (basePlan != null && newPlan != null && basePlan.totalInterestMinor > newPlan.totalInterestMinor) {
            DividerLine()
            ListRow(
                stringResource(Res.string.planning_debt_interest_saved),
                null,
                state.maskedCurrency(basePlan.totalInterestMinor - newPlan.totalInterestMinor),
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}

/** When each savings goal is reached with the leftover shared between them. */
@Composable
private fun WhatIfGoalsCard(
    state: AppState,
    goals: List<SavingsGoal>,
    goalExtra: Long,
    saved: (SavingsGoal) -> Long?,
    monthLabel: (Int) -> String,
) {
    val remaining = goals.map { (it.targetMinor - (saved(it) ?: 0)).coerceAtLeast(0) }
    val timeline = GoalTimeline.plan(goals.mapIndexed { i, goal -> GoalInput(goal.id, remaining[i]) }, goalExtra, GoalSplit.EVEN)
    SectionCard(
        stringResource(Res.string.module_savings_goals),
        stringResource(Res.string.planning_what_if_goals_shared, state.maskedCurrency(goalExtra)),
    ) {
        goals.forEachIndexed { index, goal ->
            if (index > 0) DividerLine()
            val months = timeline.goals[index].reachedMonth
            ListRow(
                maskedName(goal.name),
                stringResource(Res.string.planning_goals_amount_to_go, state.maskedCurrency(remaining[index])),
                when (months) {
                    null -> stringResource(Res.string.planning_goals_not_yet)
                    0 -> stringResource(Res.string.planning_goals_reached)
                    else -> monthLabel(months)
                },
                leading = RowLeading.Icon(Lucide.PiggyBank),
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}
