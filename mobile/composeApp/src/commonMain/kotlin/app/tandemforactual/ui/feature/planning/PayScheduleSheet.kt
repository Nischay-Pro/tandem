@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PlannedSchedule
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.ScheduleChoiceField
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProblemField
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.rememberFieldProblem
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_biweekly_detail
import app.tandemforactual.ui.generated.resources.paycheck_choose_date
import app.tandemforactual.ui.generated.resources.paycheck_choose_schedule
import app.tandemforactual.ui.generated.resources.paycheck_error_amount
import app.tandemforactual.ui.generated.resources.paycheck_error_date
import app.tandemforactual.ui.generated.resources.paycheck_error_pay_days
import app.tandemforactual.ui.generated.resources.paycheck_error_schedule
import app.tandemforactual.ui.generated.resources.paycheck_first_payday
import app.tandemforactual.ui.generated.resources.paycheck_how_often
import app.tandemforactual.ui.generated.resources.paycheck_irregular_sheet_detail
import app.tandemforactual.ui.generated.resources.paycheck_monthly_detail
import app.tandemforactual.ui.generated.resources.paycheck_next_payday
import app.tandemforactual.ui.generated.resources.paycheck_schedule_detail
import app.tandemforactual.ui.generated.resources.paycheck_schedule_field
import app.tandemforactual.ui.generated.resources.paycheck_second_payday
import app.tandemforactual.ui.generated.resources.paycheck_semimonthly_detail
import app.tandemforactual.ui.generated.resources.paycheck_sheet_title
import app.tandemforactual.ui.generated.resources.paycheck_take_home
import app.tandemforactual.ui.generated.resources.paycheck_weekly_detail
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Sets when pay arrives: a frequency with the next payday, a schedule from Actual to follow, or irregular income. */
@Composable
internal fun PayScheduleSheet(
    visible: Boolean,
    pay: PaySchedule?,
    incomeSchedules: List<PlannedSchedule>,
    settings: BudgetDisplaySettings?,
    readOnly: Boolean,
    saving: Boolean,
    onSave: (PaySchedule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ProvideNumberKeypad(settings.numberSeparators()) {
        PayScheduleContent(visible, pay, incomeSchedules, settings, readOnly, saving, onSave, onDelete, onDismiss)
    }
}

@Composable
private fun PayScheduleContent(
    visible: Boolean,
    pay: PaySchedule?,
    incomeSchedules: List<PlannedSchedule>,
    settings: BudgetDisplaySettings?,
    readOnly: Boolean,
    saving: Boolean,
    onSave: (PaySchedule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val keypad = currentNumberKeypad()
    var frequency by rememberSaveable(visible) { mutableStateOf(pay?.frequency ?: PayFrequency.BIWEEKLY) }
    var date by rememberSaveable(visible) { mutableStateOf(pay?.nextPayday) }
    var scheduleId by rememberSaveable(visible) { mutableStateOf(pay?.scheduleId) }
    var weekday by rememberSaveable(visible) { mutableStateOf(pay?.paydayWeekday ?: DEFAULT_WEEKDAY) }
    var payDays by rememberSaveable(visible, stateSaver = PayDaysSaver) { mutableStateOf(twoPayDays(pay?.payDays)) }
    var takeHome by rememberSaveable(visible) { mutableStateOf(pay?.takeHomeMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    val problem = rememberFieldProblem(visible)
    val choices = PayFrequency.entries.filter { it != PayFrequency.SCHEDULE || incomeSchedules.isNotEmpty() || pay?.frequency == it }
    val fields = listOf(frequency, date, scheduleId, weekday, payDays, takeHome)
    val close = rememberFormDiscardGuard(visible, fields, saved = true, onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.paycheck_sheet_title), onClose = close) },
            actions = {
                NumberKeypadSlot()
                PayScheduleActions(pay != null, readOnly, saving, onDelete) {
                    if (!keypad.commit()) return@PayScheduleActions
                    val amount = takeHome.takeIf(String::isNotBlank)?.let { parseAmountMinorUnits(it, settings) }
                    val draft = paySchedule(frequency, date, amount, scheduleId, payDays, weekday)
                    val refused = payScheduleProblem(draft, amountTyped = takeHome.isNotBlank())
                    problem.settle(refused, refused?.let(::payProblemField))
                    if (refused == null) onSave(draft)
                }
            },
        ) {
            SheetLabel(stringResource(Res.string.paycheck_how_often))
            PillGrid(choices.map { it to stringResource(it.label()) }, frequency, { frequency = it }, columns = 2)
            Text(stringResource(frequency.detail()), color = tandemPalette.muted, fontSize = TandemTypography.label)
            if (frequency.needsDate()) {
                val label = stringResource(Res.string.paycheck_next_payday)
                ProblemField(problem, PAY_DATE) { edited ->
                    DateField(label, date, stringResource(Res.string.paycheck_choose_date)) {
                        edited()
                        date = it
                    }
                }
            }
            if (frequency == PayFrequency.WEEKLY) WeekdayPicker(weekday) { weekday = it }
            PayScheduleExtras(frequency, payDays, { payDays = it }, incomeSchedules, scheduleId, problem) { scheduleId = it }
            ProblemField(problem, PAY_TAKE_HOME) { edited ->
                AmountTextField(
                    settings,
                    PAY_TAKE_HOME,
                    stringResource(Res.string.paycheck_take_home),
                    takeHome,
                    {
                        edited()
                        takeHome = it
                    },
                )
            }
        }
    }
}

private val PayDaysSaver =
    listSaver<List<Int>, Int>(save = { it }, restore = { it })

/** The two days of the month twice-monthly pay lands on, or the usual pair when [days] doesn't hold two. */
internal fun twoPayDays(days: List<Int>?): List<Int> = days?.takeIf { it.size == 2 } ?: PaySchedule.DEFAULT_PAY_DAYS

/** The first thing to fix before the paydays can be saved, or null. */
internal fun payScheduleProblem(
    draft: PaySchedule,
    amountTyped: Boolean,
): StringResource? =
    when {
        draft.frequency.needsDate() && draft.nextPayday == null -> Res.string.paycheck_error_date
        draft.frequency == PayFrequency.SCHEDULE && draft.scheduleId == null -> Res.string.paycheck_error_schedule
        draft.frequency == PayFrequency.SEMIMONTHLY && !PaySchedule.valid(draft.payDays) -> Res.string.paycheck_error_pay_days
        amountTyped && (draft.takeHomeMinor ?: 0) <= 0 -> Res.string.paycheck_error_amount
        else -> null
    }

@Composable
private fun PayScheduleExtras(
    frequency: PayFrequency,
    payDays: List<Int>,
    onPayDays: (List<Int>) -> Unit,
    incomeSchedules: List<PlannedSchedule>,
    scheduleId: String?,
    problem: FieldProblem,
    onScheduleId: (String) -> Unit,
) {
    if (frequency == PayFrequency.SEMIMONTHLY) {
        ProblemField(problem, PAY_DAYS) { edited ->
            PayDayField(Res.string.paycheck_first_payday, payDays[0]) {
                edited()
                onPayDays(listOf(it, payDays[1]))
            }
            PayDayField(Res.string.paycheck_second_payday, payDays[1]) {
                edited()
                onPayDays(listOf(payDays[0], it))
            }
        }
    }
    if (frequency == PayFrequency.SCHEDULE) {
        ProblemField(problem, PAY_SCHEDULE) { edited ->
            ScheduleChoiceField(
                stringResource(Res.string.paycheck_schedule_field),
                incomeSchedules.firstOrNull { it.id == scheduleId }?.name ?: stringResource(Res.string.paycheck_choose_schedule),
                incomeSchedules.map { it.id to it.name },
            ) {
                edited()
                onScheduleId(it)
            }
        }
    }
}

private const val PAY_DATE = "pay.date"
private const val PAY_DAYS = "pay.days"
private const val PAY_SCHEDULE = "pay.schedule"
private const val PAY_TAKE_HOME = "pay.takehome"

internal fun payProblemField(problem: StringResource): String =
    when (problem) {
        Res.string.paycheck_error_date -> PAY_DATE
        Res.string.paycheck_error_schedule -> PAY_SCHEDULE
        Res.string.paycheck_error_pay_days -> PAY_DAYS
        else -> PAY_TAKE_HOME
    }

private fun paySchedule(
    frequency: PayFrequency,
    date: String?,
    amount: Long?,
    scheduleId: String?,
    payDays: List<Int>,
    weekday: Int,
) = PaySchedule(
    frequency,
    date.takeIf { frequency.needsDate() },
    amount,
    scheduleId.takeIf { frequency == PayFrequency.SCHEDULE },
    payDays.sorted(),
    weekday.takeIf { frequency == PayFrequency.WEEKLY },
)

private fun PayFrequency.needsDate() = this == PayFrequency.BIWEEKLY || this == PayFrequency.MONTHLY

private const val DEFAULT_WEEKDAY = 5

private fun PayFrequency.detail(): StringResource =
    when (this) {
        PayFrequency.WEEKLY -> Res.string.paycheck_weekly_detail
        PayFrequency.BIWEEKLY -> Res.string.paycheck_biweekly_detail
        PayFrequency.SEMIMONTHLY -> Res.string.paycheck_semimonthly_detail
        PayFrequency.MONTHLY -> Res.string.paycheck_monthly_detail
        PayFrequency.IRREGULAR -> Res.string.paycheck_irregular_sheet_detail
        PayFrequency.SCHEDULE -> Res.string.paycheck_schedule_detail
    }
