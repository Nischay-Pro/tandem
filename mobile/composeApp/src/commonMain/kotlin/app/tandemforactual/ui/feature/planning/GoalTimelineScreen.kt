@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.GoalInput
import app.tandemforactual.data.planning.GoalSplit
import app.tandemforactual.data.planning.GoalTimeline
import app.tandemforactual.data.planning.GoalTimelinePlan
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.monthFromNow
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.updatePlanningInputs
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.core.ui.saved
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowAction
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_goals_add
import app.tandemforactual.ui.generated.resources.planning_goals_add_monthly
import app.tandemforactual.ui.generated.resources.planning_goals_already_there
import app.tandemforactual.ui.generated.resources.planning_goals_amount_to_go
import app.tandemforactual.ui.generated.resources.planning_goals_each_month
import app.tandemforactual.ui.generated.resources.planning_goals_empty_detail
import app.tandemforactual.ui.generated.resources.planning_goals_empty_title
import app.tandemforactual.ui.generated.resources.planning_goals_every_reached_by
import app.tandemforactual.ui.generated.resources.planning_goals_fully_saved
import app.tandemforactual.ui.generated.resources.planning_goals_late
import app.tandemforactual.ui.generated.resources.planning_goals_move_up
import app.tandemforactual.ui.generated.resources.planning_goals_move_up_hint
import app.tandemforactual.ui.generated.resources.planning_goals_not_linked
import app.tandemforactual.ui.generated.resources.planning_goals_not_within
import app.tandemforactual.ui.generated.resources.planning_goals_not_yet
import app.tandemforactual.ui.generated.resources.planning_goals_note
import app.tandemforactual.ui.generated.resources.planning_goals_now
import app.tandemforactual.ui.generated.resources.planning_goals_on_time
import app.tandemforactual.ui.generated.resources.planning_goals_one_at_a_time
import app.tandemforactual.ui.generated.resources.planning_goals_reached
import app.tandemforactual.ui.generated.resources.planning_goals_reached_by
import app.tandemforactual.ui.generated.resources.planning_goals_split_evenly
import app.tandemforactual.ui.generated.resources.planning_goals_tap_hint
import app.tandemforactual.ui.generated.resources.planning_goals_timeline
import app.tandemforactual.ui.generated.resources.planning_goals_timeline_evenly
import app.tandemforactual.ui.generated.resources.planning_goals_timeline_in_order
import app.tandemforactual.ui.generated.resources.planning_goals_to_go
import app.tandemforactual.ui.generated.resources.planning_goals_yours
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val MIN_SPACER_WEIGHT = 0.001f
private const val UNDATED_LAST = "9999"

/** When each savings goal is reached for a monthly amount, filling them one at a time or all at once. */
@Composable
internal fun GoalTimelineScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
) {
    val editors = rememberPlanningEditors(state, mobileSession, month, "goals")
    val goals = mobileSession.planning.savingsGoals
    val today = platformTodayIsoDate()
    if (goals.isEmpty()) {
        NoGoals { editors.editGoal(null) }
        return
    }
    val converter = mobileSession.budgetCurrencyConverter(state)
    val accounts = remember(liveAccounts, converter) { converter.inBudgetCurrency(liveAccounts) }
    val suggested = rememberSuggestedMonthly(goals, month, today, accounts)
    val typed = state.planningInputs
    val amountText = typed.goalMonthly ?: if (suggested > 0) formatAmount(suggested, state.budgetDisplaySettings) else ""
    val split = typed.goalSplit
    val ordered = goals.inFundingOrder(typed.goalOrder)
    val monthly = parseAmountMinorUnits(amountText, state.budgetDisplaySettings)?.coerceAtLeast(0) ?: 0
    val inputs = ordered.map { GoalInput(it.id, it.targetMinor - (it.saved(month, accounts) ?: 0)) }
    val plan = remember(inputs, monthly, split) { GoalTimeline.plan(inputs, monthly, split) }
    val horizon = plan.goals.maxOfOrNull { it.reachedMonth ?: 0 }?.coerceAtLeast(1) ?: 1
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) {
        PageColumns(
            primary = {
                GoalTimelineSummary(state, goals.size, plan, monthly, today, inputs)
                GoalTimelineControls(
                    state,
                    amountText,
                    { state.updatePlanningInputs { copy(goalMonthly = it) } },
                    split,
                ) { state.updatePlanningInputs { copy(goalSplit = it) } }
                GoalTimelineCard(plan, ordered, split, today, horizon)
            },
            secondary = {
                GoalPriorityList(
                    state = state,
                    ordered = ordered,
                    plan = plan,
                    inputs = inputs,
                    split = split,
                    today = today,
                    saved = { it.saved(month, accounts) },
                    onEdit = { editors.editGoal(it) },
                    onMoveUp = { index ->
                        val order = ordered.map { it.id }.toMutableList().apply { add(index - 1, removeAt(index)) }
                        state.updatePlanningInputs { copy(goalOrder = order) }
                    },
                )
                MissingRatesMessage(
                    converter.missingRates(
                        liveAccounts.filter { account -> goals.any { it.accountId == account.id } },
                    ),
                )
                InlineMessage(stringResource(Res.string.planning_goals_note), InlineMessageKind.INFO)
            },
        )
    }
}

@Composable
private fun rememberSuggestedMonthly(
    goals: List<SavingsGoal>,
    month: LiveBudgetMonthSummary?,
    today: String,
    accounts: List<LiveAccountSummary>,
): Long =
    remember(goals, month, today, accounts) {
        goals.sumOf { goal ->
            val saved = goal.saved(month, accounts) ?: 0
            goal.targetDate?.let { PlanningMath.monthlyToTarget(goal.targetMinor, saved, PlanningMath.monthsBetween(today, it)) } ?: 0
        }
    }

/** The goals in the order they were moved to, then the others by target date, earliest first and undated last. */
internal fun List<SavingsGoal>.inFundingOrder(moved: List<String>): List<SavingsGoal> {
    val byDate = sortedWith(compareBy<SavingsGoal> { it.targetDate ?: UNDATED_LAST }.thenBy { it.name.lowercase() })
    return moved.mapNotNull { id -> firstOrNull { it.id == id } } + byDate.filter { it.id !in moved }
}

@Composable
private fun NoGoals(onAdd: () -> Unit) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.planning_goals_empty_title),
            stringResource(Res.string.planning_goals_empty_detail),
            actionLabel = stringResource(Res.string.planning_goals_add),
            onAction = onAdd,
        )
    }
}

@Composable
private fun GoalTimelineControls(
    state: AppState,
    amountText: String,
    onAmountText: (String) -> Unit,
    split: GoalSplit,
    onSplit: (GoalSplit) -> Unit,
) {
    AmountTextField(
        state.budgetDisplaySettings,
        "goals.monthly",
        stringResource(Res.string.planning_goals_each_month),
        amountText,
        onAmountText,
    )
    WrappingFilterPills(
        listOf(
            GoalSplit.PRIORITY to stringResource(Res.string.planning_goals_one_at_a_time),
            GoalSplit.EVEN to stringResource(Res.string.planning_goals_split_evenly),
        ),
        split,
        onSplit,
    )
}

/** When every goal is reached for the chosen amount, and how much is left to save. */
@Composable
private fun GoalTimelineSummary(
    state: AppState,
    goalCount: Int,
    plan: GoalTimelinePlan,
    monthly: Long,
    today: String,
    inputs: List<GoalInput>,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(if (goalCount == 1) Res.string.planning_goals_reached_by else Res.string.planning_goals_every_reached_by),
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            when {
                plan.months == 0 -> stringResource(Res.string.planning_goals_already_there)
                plan.months == null && monthly == 0L -> stringResource(Res.string.planning_goals_add_monthly)
                plan.months == null -> stringResource(Res.string.planning_goals_not_within)
                else -> monthFromNow(today, plan.months ?: 0)
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
        )
        Text(
            pluralStringResource(
                Res.plurals.planning_goals_to_go,
                goalCount,
                state.maskedCurrency(inputs.sumOf { it.remainingMinor.coerceAtLeast(0) }),
                goalCount,
            ),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
}

/** One bar per goal showing when it starts getting money and when it is reached. */
@Composable
private fun GoalTimelineCard(
    plan: GoalTimelinePlan,
    ordered: List<SavingsGoal>,
    split: GoalSplit,
    today: String,
    horizon: Int,
) {
    val palette = tandemPalette
    SectionCard(
        stringResource(Res.string.planning_goals_timeline),
        stringResource(
            if (split == GoalSplit.PRIORITY) {
                Res.string.planning_goals_timeline_in_order
            } else {
                Res.string.planning_goals_timeline_evenly
            },
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(TandemSpacing.large)
                .animateContentSize(tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS)),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            plan.goals.forEach { milestone ->
                val goal = ordered.first { it.id == milestone.id }
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            maskedName(goal.name),
                            Modifier.weight(1f).padding(end = TandemSpacing.small),
                            color = palette.text,
                            fontSize = TandemTypography.compactBody,
                        )
                        Text(
                            milestone.reachedMonth?.let {
                                if (it == 0) stringResource(Res.string.planning_goals_reached) else monthFromNow(today, it)
                            } ?: stringResource(Res.string.planning_goals_not_yet),
                            color = palette.muted,
                            fontSize = TandemTypography.caption,
                        )
                    }
                    TimelineBar(milestone.startMonth, milestone.reachedMonth, horizon)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.planning_goals_now),
                    Modifier.weight(1f),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
                Text(monthFromNow(today, horizon), color = palette.muted, fontSize = TandemTypography.caption)
            }
        }
    }
}

/** The goals in funding order, each with what is left and whether it lands on time. */
@Composable
private fun GoalPriorityList(
    state: AppState,
    ordered: List<SavingsGoal>,
    plan: GoalTimelinePlan,
    inputs: List<GoalInput>,
    split: GoalSplit,
    today: String,
    saved: (SavingsGoal) -> Long?,
    onEdit: (SavingsGoal?) -> Unit,
    onMoveUp: (Int) -> Unit,
) {
    SectionCard(
        stringResource(Res.string.planning_goals_yours),
        stringResource(if (split == GoalSplit.PRIORITY) Res.string.planning_goals_move_up_hint else Res.string.planning_goals_tap_hint),
        stringResource(Res.string.planning_goals_add),
        onClick = { onEdit(null) },
    ) {
        ordered.forEachIndexed { index, goal ->
            if (index > 0) DividerLine()
            val milestone = plan.goals.first { it.id == goal.id }
            val remaining = inputs.first { it.id == goal.id }.remainingMinor.coerceAtLeast(0)
            val target = goal.targetDate
            val reached = milestone.reachedMonth
            val lateness =
                when {
                    target == null || reached == null -> {
                        null
                    }

                    reached <= PlanningMath.monthsBetween(today, target) -> {
                        stringResource(Res.string.planning_goals_on_time, formatLiveDate(target))
                    }

                    else -> {
                        stringResource(Res.string.planning_goals_late, formatLiveDate(target))
                    }
                }
            ListRow(
                if (split == GoalSplit.PRIORITY) "${index + 1}. ${maskedName(goal.name)}" else maskedName(goal.name),
                listOfNotNull(
                    if (remaining == 0L) {
                        stringResource(Res.string.planning_goals_fully_saved)
                    } else {
                        stringResource(Res.string.planning_goals_amount_to_go, state.maskedCurrency(remaining))
                    },
                    if (saved(goal) == null) stringResource(Res.string.planning_goals_not_linked) else null,
                    lateness,
                ).joinToString(" · "),
                leading = RowLeading.Icon(Lucide.PiggyBank),
                onClick = { onEdit(goal) },
                options =
                    ListRowOptions(
                        showChevron = false,
                        trailingAction =
                            if (split == GoalSplit.PRIORITY && index > 0) {
                                ListRowAction(
                                    Lucide.ArrowUp,
                                    stringResource(Res.string.planning_goals_move_up, maskedName(goal.name)),
                                ) { onMoveUp(index) }
                            } else {
                                null
                            },
                    ),
            )
        }
    }
}

@Composable
private fun TimelineBar(
    startMonth: Int?,
    reachedMonth: Int?,
    horizon: Int,
) {
    val palette = tandemPalette
    val start = ((startMonth ?: horizon) - 1).coerceAtLeast(0).toFloat() / horizon
    val end = (reachedMonth ?: horizon).toFloat() / horizon
    val reveal by animateFloatAsState(end, tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS), label = "goal-timeline")
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(palette.raised),
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (start > 0f) Spacer(Modifier.weight(start))
            val span = (reveal - start).coerceAtLeast(0.02f)
            Box(
                Modifier
                    .weight(span)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(if (reachedMonth == null) palette.warning else palette.accent),
            )
            val rest = 1f - start - span
            if (rest > MIN_SPACER_WEIGHT) Spacer(Modifier.weight(rest))
        }
    }
}
