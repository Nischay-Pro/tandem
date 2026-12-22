@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PlannedSchedule
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.ScheduleChoiceField
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_biweekly_detail
import app.tandemforactual.ui.generated.resources.paycheck_choose_date
import app.tandemforactual.ui.generated.resources.paycheck_choose_schedule
import app.tandemforactual.ui.generated.resources.paycheck_day_option
import app.tandemforactual.ui.generated.resources.paycheck_error_amount
import app.tandemforactual.ui.generated.resources.paycheck_error_date
import app.tandemforactual.ui.generated.resources.paycheck_error_pay_days
import app.tandemforactual.ui.generated.resources.paycheck_error_schedule
import app.tandemforactual.ui.generated.resources.paycheck_first_payday
import app.tandemforactual.ui.generated.resources.paycheck_how_often
import app.tandemforactual.ui.generated.resources.paycheck_irregular_sheet_detail
import app.tandemforactual.ui.generated.resources.paycheck_last_day_option
import app.tandemforactual.ui.generated.resources.paycheck_monthly_detail
import app.tandemforactual.ui.generated.resources.paycheck_next_payday
import app.tandemforactual.ui.generated.resources.paycheck_payday_weekday
import app.tandemforactual.ui.generated.resources.paycheck_remove
import app.tandemforactual.ui.generated.resources.paycheck_remove_keep
import app.tandemforactual.ui.generated.resources.paycheck_remove_message
import app.tandemforactual.ui.generated.resources.paycheck_remove_title
import app.tandemforactual.ui.generated.resources.paycheck_save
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
    var frequency by rememberSaveable(visible) { mutableStateOf(pay?.frequency ?: PayFrequency.BIWEEKLY) }
    var date by rememberSaveable(visible) { mutableStateOf(pay?.nextPayday) }
    var scheduleId by rememberSaveable(visible) { mutableStateOf(pay?.scheduleId) }
    var weekday by rememberSaveable(visible) { mutableStateOf(pay?.paydayWeekday ?: DEFAULT_WEEKDAY) }
    var payDays by rememberSaveable(visible, stateSaver = PayDaysSaver) { mutableStateOf(twoPayDays(pay?.payDays)) }
    var takeHome by rememberSaveable(visible) { mutableStateOf(pay?.takeHomeMinor?.let { formatAmount(it, settings) }.orEmpty()) }
    var error by remember(visible) { mutableStateOf<StringResource?>(null) }
    val choices = PayFrequency.entries.filter { it != PayFrequency.SCHEDULE || incomeSchedules.isNotEmpty() || pay?.frequency == it }
    val fields = listOf(frequency, date, scheduleId, weekday, payDays, takeHome)
    val close = rememberFormDiscardGuard(visible, fields, saved = true, onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.paycheck_sheet_title), onClose = close) },
            actions = {
                PayScheduleActions(pay != null, readOnly, saving, onDelete) {
                    val amount = takeHome.takeIf(String::isNotBlank)?.let { parseAmountMinorUnits(it, settings) }
                    val dated = date.takeIf { frequency.needsDate() }
                    val followed = scheduleId.takeIf { frequency == PayFrequency.SCHEDULE }
                    val chosenWeekday = weekday.takeIf { frequency == PayFrequency.WEEKLY }
                    val draft = PaySchedule(frequency, dated, amount, followed, payDays.sorted(), chosenWeekday)
                    error = payScheduleProblem(draft, amountTyped = takeHome.isNotBlank())
                    if (error == null) onSave(draft)
                }
            },
        ) {
            SheetLabel(stringResource(Res.string.paycheck_how_often))
            PillGrid(choices.map { it to stringResource(it.label()) }, frequency, { frequency = it }, columns = 2)
            Text(stringResource(frequency.detail()), color = tandemPalette.muted, fontSize = TandemTypography.label)
            if (frequency.needsDate()) {
                val label = stringResource(Res.string.paycheck_next_payday)
                DateField(label, date, stringResource(Res.string.paycheck_choose_date)) { date = it }
            }
            if (frequency == PayFrequency.WEEKLY) WeekdayPicker(weekday) { weekday = it }
            if (frequency == PayFrequency.SEMIMONTHLY) {
                PayDayField(Res.string.paycheck_first_payday, payDays[0]) { payDays = listOf(it, payDays[1]) }
                PayDayField(Res.string.paycheck_second_payday, payDays[1]) { payDays = listOf(payDays[0], it) }
            }
            if (frequency == PayFrequency.SCHEDULE) {
                ScheduleChoiceField(
                    stringResource(Res.string.paycheck_schedule_field),
                    incomeSchedules.firstOrNull { it.id == scheduleId }?.name ?: stringResource(Res.string.paycheck_choose_schedule),
                    incomeSchedules.map { it.id to it.name },
                ) { scheduleId = it }
            }
            TextFieldCard(stringResource(Res.string.paycheck_take_home), takeHome, { takeHome = it }, settings.amountOptions())
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
}

@Composable
private fun PayScheduleActions(
    removable: Boolean,
    readOnly: Boolean,
    saving: Boolean,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (removable) PayScheduleRemoveButton(Modifier.weight(1f), !readOnly && !saving, onDelete)
        TandemActionButton(
            stringResource(Res.string.paycheck_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = !readOnly,
            loading = saving,
            onClick = onSave,
        )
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
private fun SheetLabel(text: String) {
    Text(text, color = tandemPalette.text, fontSize = TandemTypography.label, fontWeight = FontWeight.SemiBold)
}

/** The weekday weekly pay lands on, in the locale's week order. */
@Composable
private fun WeekdayPicker(
    weekday: Int,
    onSelect: (Int) -> Unit,
) {
    SheetLabel(stringResource(Res.string.paycheck_payday_weekday))
    PillGrid(weekdaysInLocaleOrder().map { it to shortWeekdayName(it) }, weekday, onSelect, columns = 4)
}

/** One of the two days of the month pay arrives on, from the 1st to the last day. */
@Composable
private fun PayDayField(
    label: StringResource,
    day: Int,
    onSelect: (Int) -> Unit,
) {
    val options = (1..PaySchedule.LAST_DAY).map { it.toString() to payDayOption(it) }
    ScheduleChoiceField(stringResource(label), payDayOption(day), options) { onSelect(it.toInt()) }
}

@Composable
private fun payDayOption(day: Int): String =
    if (day ==
        PaySchedule.LAST_DAY
    ) {
        stringResource(Res.string.paycheck_last_day_option)
    } else {
        stringResource(Res.string.paycheck_day_option, day)
    }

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

@Composable
private fun PayScheduleRemoveButton(
    modifier: Modifier,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.paycheck_remove),
        DestructiveConfirmation(
            stringResource(Res.string.paycheck_remove_title),
            stringResource(Res.string.paycheck_remove_message),
            stringResource(Res.string.paycheck_remove),
            stringResource(Res.string.paycheck_remove_keep),
        ),
        modifier,
        enabled = enabled,
        onConfirm = onDelete,
    )
}
