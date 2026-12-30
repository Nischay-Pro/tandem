@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PaycheckPlanner
import app.tandemforactual.data.planning.PlannedSchedule
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyBudgetTemplate
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.scheduleCategoryId
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_forecast_show_this_month
import app.tandemforactual.ui.generated.resources.paycheck_intro
import app.tandemforactual.ui.generated.resources.paycheck_intro_title
import app.tandemforactual.ui.generated.resources.paycheck_open_this_month
import app.tandemforactual.ui.generated.resources.paycheck_set_up
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Splits upcoming bills across paychecks, so each is covered by the pay that lands before it, and assigns what the
 * next one needs straight from To budget. Paydays are kept in Tandem's planning records; only budget amounts reach Actual.
 */
@Composable
internal fun PaycheckPlannerScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
    month: LiveBudgetMonthSummary?,
) {
    val today = platformTodayIsoDate()
    val pay = mobileSession.planning.paySchedule
    var editing by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    val rules = mobileSession.ruleRecords
    val planned = remember(schedules, rules) { plannedSchedules(schedules, rules) }
    val submit = rememberSubmitOnce()
    when {
        pay == null -> {
            PageColumn {
                EmptyState(
                    stringResource(Res.string.paycheck_intro_title),
                    stringResource(Res.string.paycheck_intro),
                    actionLabel = stringResource(Res.string.paycheck_set_up).takeUnless { state.readOnlyMode },
                    onAction = { editing = true }.takeUnless { state.readOnlyMode },
                    icon = Lucide.CalendarClock,
                )
            }
        }

        month == null || state.selectedMonthId != today.take(MONTH_LENGTH) -> {
            PageColumn {
                EmptyState(
                    stringResource(Res.string.paycheck_open_this_month),
                    actionLabel = stringResource(Res.string.insights_forecast_show_this_month),
                    onAction = { state.selectedMonthId = today.take(MONTH_LENGTH) },
                )
            }
        }

        else -> {
            PaycheckPlanContent(state, mobileSession, pay, planned, month, today) { editing = true }
        }
    }
    PayScheduleSheet(
        visible = editing,
        pay = pay,
        incomeSchedules = planned.filter { it.amountMinor > 0 },
        settings = state.budgetDisplaySettings,
        readOnly = state.readOnlyMode,
        saving = submit.running,
        onSave = { saved ->
            submit.attempt {
                if (mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.savePaySchedule(budget, saved) }) {
                    editing =
                        false
                }
            }
        },
        onDelete = {
            submit.attempt {
                if (mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.deletePaySchedule(budget) }) {
                    editing =
                        false
                }
            }
        },
        onDismiss = { editing = false },
    )
}

@Composable
private fun PaycheckPlanContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    pay: PaySchedule,
    planned: List<PlannedSchedule>,
    month: LiveBudgetMonthSummary,
    today: String,
    onEdit: () -> Unit,
) {
    val categories = month.groups.filterNot { it.isIncome }.flatMap { it.categories }
    val plan =
        remember(pay, planned, month, today) {
            PaycheckPlanner.plan(pay, today, planned, categories.associate { it.id to it.balanceMinor })
        }
    val names = categories.associate { it.id to it.name }
    val canAssign = !state.isTrackingBudget && !state.readOnlyMode
    val assignments = PaycheckPlanner.assignNow(plan.current, month.toBudgetMinor ?: 0)
    val scope = rememberCoroutineScope()
    val haptics = rememberTandemHaptics()
    val words = { minor: Long -> state.maskedCurrency(minor) }
    LaunchedEffect(Unit) { mobileSession.feedback.clearBudgetActionMessage() }
    PageColumns(
        primary = {
            PaydaysCard(pay, planned, today, onEdit.takeUnless { state.readOnlyMode })
            CoverNowCard(
                plan.current,
                names,
                words,
                CoverNowAction(
                    shortMinor = (plan.current.totalMinor - (month.toBudgetMinor ?: 0)).takeIf { canAssign && it > 0 },
                    assignMinor = assignments.sumOf { it.second }.takeIf { canAssign && it > 0 },
                    working = mobileSession.isPerformingBudgetAction,
                ),
                feedback = { budgetActionFeedbackMessage(mobileSession) },
            ) {
                scope.launch {
                    val assigned = categories.associate { it.id to it.assignedMinor }
                    val applied =
                        mobileSession.budgetEdits.applyBudgetTemplate(
                            state.selectedBudgetId,
                            state.selectedMonthId,
                            assignments.map { (id, added) -> id to (assigned[id] ?: 0) + added },
                            state.encryptedPassword.takeIf { it.isNotBlank() },
                        )
                    haptics.performResult(applied)
                }
            }
        },
        secondary = {
            UpcomingPaychecksCard(plan.upcoming, names, pay.takeHomeMinor, words)
            UncategorizedBillsNote(plan.uncategorizedBills)
        },
    )
}

/** Each schedule as the planner needs it: the category its rule sets and, for a range, the larger payment. */
internal fun plannedSchedules(
    schedules: List<LiveScheduleSummary>,
    rules: List<BudgetRecordEntity>,
): List<PlannedSchedule> =
    schedules.mapNotNull { schedule ->
        val amount =
            schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> if (low < 0) minOf(low, high) else maxOf(low, high) }
        amount?.let {
            PlannedSchedule(
                schedule.id,
                schedule.name,
                scheduleCategoryId(rules, schedule.ruleId),
                it,
                schedule.nextDate,
                schedule.dateValueJson,
            )
        }
    }
