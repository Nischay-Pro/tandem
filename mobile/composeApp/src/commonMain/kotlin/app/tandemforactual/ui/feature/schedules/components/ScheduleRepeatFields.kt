@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.format.ordinal
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.ui.DatePickerDialog
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.FeedbackMessageView
import app.tandemforactual.ui.design.feedback.FeedbackPresentation
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_interval_daily
import app.tandemforactual.ui.generated.resources.backup_interval_monthly
import app.tandemforactual.ui.generated.resources.backup_interval_weekly
import app.tandemforactual.ui.generated.resources.bank_sync_never
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.schedules_add_another_day
import app.tandemforactual.ui.generated.resources.schedules_choose_end_date
import app.tandemforactual.ui.generated.resources.schedules_end_date
import app.tandemforactual.ui.generated.resources.schedules_ends
import app.tandemforactual.ui.generated.resources.schedules_ends_after_repeats
import app.tandemforactual.ui.generated.resources.schedules_ends_on_date
import app.tandemforactual.ui.generated.resources.schedules_every_days
import app.tandemforactual.ui.generated.resources.schedules_every_months
import app.tandemforactual.ui.generated.resources.schedules_every_weeks
import app.tandemforactual.ui.generated.resources.schedules_every_years
import app.tandemforactual.ui.generated.resources.schedules_next_dates
import app.tandemforactual.ui.generated.resources.schedules_next_dates_title
import app.tandemforactual.ui.generated.resources.schedules_no_upcoming_dates
import app.tandemforactual.ui.generated.resources.schedules_number_of_repeats
import app.tandemforactual.ui.generated.resources.schedules_remove_day
import app.tandemforactual.ui.generated.resources.schedules_repeat_day
import app.tandemforactual.ui.generated.resources.schedules_repeat_last
import app.tandemforactual.ui.generated.resources.schedules_repeat_once
import app.tandemforactual.ui.generated.resources.schedules_repeat_specific_days
import app.tandemforactual.ui.generated.resources.schedules_repeat_which
import app.tandemforactual.ui.generated.resources.schedules_repeats
import app.tandemforactual.ui.generated.resources.schedules_skip_weekends
import app.tandemforactual.ui.generated.resources.schedules_starts
import app.tandemforactual.ui.generated.resources.schedules_weekday_friday
import app.tandemforactual.ui.generated.resources.schedules_weekday_monday
import app.tandemforactual.ui.generated.resources.schedules_weekday_saturday
import app.tandemforactual.ui.generated.resources.schedules_weekday_sunday
import app.tandemforactual.ui.generated.resources.schedules_weekday_thursday
import app.tandemforactual.ui.generated.resources.schedules_weekday_tuesday
import app.tandemforactual.ui.generated.resources.schedules_weekday_wednesday
import app.tandemforactual.ui.generated.resources.schedules_weekend_after
import app.tandemforactual.ui.generated.resources.schedules_weekend_before
import app.tandemforactual.ui.generated.resources.schedules_weekend_move_to
import app.tandemforactual.ui.generated.resources.shared_bills_yearly
import app.tandemforactual.ui.generated.resources.sync_field_date
import com.composables.icons.lucide.CalendarArrowUp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CalendarX2
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val INTERVAL_DIGITS = 3
private const val OCCURRENCES_DIGITS = 6

private val FREQUENCIES =
    listOf(
        "once" to Res.string.schedules_repeat_once,
        "daily" to Res.string.backup_interval_daily,
        "weekly" to Res.string.backup_interval_weekly,
        "monthly" to Res.string.backup_interval_monthly,
        "yearly" to Res.string.shared_bills_yearly,
    )

private val PATTERN_TYPES =
    listOf(
        "day" to Res.string.schedules_repeat_day,
        "MO" to Res.string.schedules_weekday_monday,
        "TU" to Res.string.schedules_weekday_tuesday,
        "WE" to Res.string.schedules_weekday_wednesday,
        "TH" to Res.string.schedules_weekday_thursday,
        "FR" to Res.string.schedules_weekday_friday,
        "SA" to Res.string.schedules_weekday_saturday,
        "SU" to Res.string.schedules_weekday_sunday,
    )

/** Actual's "Last", "1st" … "31st" choices for a monthly pattern. */
@Composable
private fun patternValues(): List<Pair<String, String>> {
    val days = (1..31).map { it.toString() to ordinal(it).resolve() }
    return listOf("-1" to stringResource(Res.string.schedules_repeat_last)) + days
}

@Composable
private fun List<Pair<String, StringResource>>.labelled(): List<Pair<String, String>> = map { (id, label) -> id to stringResource(label) }

/** How often the schedule repeats, from when, on which days of the month, around weekends and until when. */
@Composable
internal fun ScheduleRepeatFields(draft: ScheduleEditDraft) {
    val frequencies = FREQUENCIES.labelled()
    SectionCard(title = "") {
        ScheduleChoiceRow(
            stringResource(Res.string.schedules_repeats),
            frequencies.labelFor(draft.frequencyDraft),
            Lucide.Repeat,
            frequencies,
        ) {
            draft.frequencyDraft = it
            if (draft.editErrorField in setOf("interval", "occurrences", "startDate", "endDate")) draft.clearEditError()
        }
        DividerLine()
        ScheduleDateRow(
            stringResource(if (draft.frequencyDraft == "once") Res.string.sync_field_date else Res.string.schedules_starts),
            stringResource(Res.string.date_picker_choose_date),
            draft.dateDraft,
            draft.rowProblem("startDate"),
            onStep = {
                draft.dateDraft = it
                draft.clearEditError("startDate")
            },
        ) {
            draft.datePickerTarget = START_FIELD
        }
    }
    if (draft.frequencyDraft != "once") {
        TextFieldCard(
            stringResource(intervalLabel(draft.frequencyDraft)),
            draft.intervalDraft,
            {
                draft.intervalDraft = it.filter(Char::isDigit).take(INTERVAL_DIGITS)
                draft.clearEditError("interval")
            },
            TextFieldOptions(
                placeholder = "1",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            ),
        )
        ScheduleFieldError(draft, "interval")
    }
    if (draft.frequencyDraft == "monthly") SchedulePatternFields(draft)
    if (draft.frequencyDraft != "once") ScheduleWeekendAndEndFields(draft)
}

@Composable
private fun ScheduleWeekendAndEndFields(draft: ScheduleEditDraft) {
    ToggleRow(stringResource(Res.string.schedules_skip_weekends), checked = draft.skipWeekendDraft) { draft.skipWeekendDraft = it }
    if (draft.skipWeekendDraft) {
        val before = stringResource(Res.string.schedules_weekend_before)
        val after = stringResource(Res.string.schedules_weekend_after)
        SectionCard(title = "") {
            ScheduleChoiceRow(
                stringResource(Res.string.schedules_weekend_move_to),
                if (draft.weekendModeDraft == "before") before else after,
                Lucide.CalendarArrowUp,
                listOf("before" to before, "after" to after),
            ) { draft.weekendModeDraft = it }
        }
    }
    ScheduleEndFields(draft)
}

private fun intervalLabel(frequency: String): StringResource =
    when (frequency) {
        "daily" -> Res.string.schedules_every_days
        "weekly" -> Res.string.schedules_every_weeks
        "monthly" -> Res.string.schedules_every_months
        else -> Res.string.schedules_every_years
    }

private fun List<Pair<String, String>>.labelFor(id: String): String = firstOrNull { it.first == id }?.second ?: id

private fun ScheduleEditDraft.replacePattern(
    index: Int,
    pattern: SchedulePattern,
) {
    patternsDraft = patternsDraft.mapIndexed { i, existing -> if (i == index) pattern else existing }
}

/** Actual's "Add specific days" list: each row is a day of the month or an nth weekday. */
@Composable
private fun SchedulePatternFields(draft: ScheduleEditDraft) {
    val patternValues = patternValues()
    val patternTypes = PATTERN_TYPES.labelled()
    draft.patternsDraft.forEachIndexed { index, pattern ->
        key(index) {
            SectionCard(title = "") {
                ScheduleChoiceRow(
                    stringResource(Res.string.schedules_repeat_which),
                    patternValues.labelFor(pattern.value.toString()),
                    Lucide.Hash,
                    patternValues,
                    trailing = {
                        TandemIconButton(
                            Lucide.X,
                            stringResource(Res.string.schedules_remove_day),
                            sizeDp = 40,
                            iconSizeDp = 18,
                            containerColor = tandemPalette.raised,
                        ) {
                            draft.patternsDraft = draft.patternsDraft.filterIndexed { i, _ -> i != index }
                        }
                    },
                ) {
                    draft.replacePattern(index, pattern.copy(value = it.toInt()))
                }
                DividerLine()
                ScheduleChoiceRow(
                    stringResource(Res.string.schedules_repeat_day),
                    patternTypes.labelFor(pattern.type),
                    Lucide.CalendarDays,
                    patternTypes,
                ) {
                    draft.replacePattern(index, pattern.copy(type = it))
                }
            }
        }
    }
    TandemActionButton(
        stringResource(
            if (draft.patternsDraft.isEmpty()) Res.string.schedules_repeat_specific_days else Res.string.schedules_add_another_day,
        ),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Plus,
    ) {
        val day =
            draft.dateDraft
                .takeLast(2)
                .toIntOrNull()
                ?.coerceIn(1, 31) ?: 1
        draft.patternsDraft = draft.patternsDraft + SchedulePattern("day", day)
    }
}

@Composable
private fun ScheduleEndFields(draft: ScheduleEditDraft) {
    val never = stringResource(Res.string.bank_sync_never)
    val afterRepeats = stringResource(Res.string.schedules_ends_after_repeats)
    val onDate = stringResource(Res.string.schedules_ends_on_date)
    SectionCard(title = "") {
        ScheduleChoiceRow(
            stringResource(Res.string.schedules_ends),
            when (draft.endModeDraft) {
                "after_n_occurrences" -> afterRepeats
                "on_date" -> onDate
                else -> never
            },
            Lucide.CalendarX2,
            listOf("never" to never, "after_n_occurrences" to afterRepeats, "on_date" to onDate),
        ) {
            draft.endModeDraft = it
            if (draft.editErrorField in setOf("occurrences", "endDate")) draft.clearEditError()
        }
        if (draft.endModeDraft == "on_date") {
            DividerLine()
            ScheduleDateRow(
                stringResource(Res.string.schedules_end_date),
                stringResource(Res.string.schedules_choose_end_date),
                draft.endDateDraft,
                draft.rowProblem("endDate"),
                onStep = {
                    draft.endDateDraft = it
                    draft.clearEditError("endDate")
                },
            ) { draft.datePickerTarget = "end" }
        }
    }
    if (draft.endModeDraft == "after_n_occurrences") {
        TextFieldCard(
            stringResource(Res.string.schedules_number_of_repeats),
            draft.endOccurrencesDraft,
            {
                draft.endOccurrencesDraft = it.filter(Char::isDigit).take(OCCURRENCES_DIGITS)
                draft.clearEditError("occurrences")
            },
            TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
        )
        ScheduleFieldError(draft, "occurrences")
    }
}

/** The next few dates the draft's rule falls on, so the repeat settings can be checked before saving. */
@Composable
internal fun ScheduleUpcomingDates(draft: ScheduleEditDraft) {
    val rule = draft.dateRule(null).toString()
    val dates = remember(rule) { upcomingScheduleDates(rule, platformTodayIsoDate(), 4) }.map { formatLiveDate(it) }
    val none = stringResource(Res.string.schedules_no_upcoming_dates)
    val spoken = if (dates.isEmpty()) none else stringResource(Res.string.schedules_next_dates, dates.joinToString("; "))
    val apart = dates.joinToString("$NO_BREAK_SPACE· ") { it.replace(' ', NO_BREAK_SPACE) }
    FeedbackMessageView(
        FeedbackMessage(
            text = if (dates.isEmpty()) none else apart,
            kind = InlineMessageKind.INFO,
            title = stringResource(Res.string.schedules_next_dates_title).takeIf { dates.isNotEmpty() },
        ),
        FeedbackPresentation.BANNER,
        Modifier
            .animateContentSize(tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTENT_SIZE_MILLIS))
            .clearAndSetSemantics { contentDescription = spoken },
    )
}

/** The date picker for the draft's start or end date. */
@Composable
internal fun ScheduleEditDatePicker(draft: ScheduleEditDraft) {
    DatePickerDialog(
        visible = draft.datePickerTarget != null,
        initialDate = if (draft.datePickerTarget == "end") draft.endDateDraft else draft.dateDraft,
        onDismiss = { draft.datePickerTarget = null },
        onSelect = { value ->
            val field = if (draft.datePickerTarget == "end") "endDate" else "startDate"
            if (draft.datePickerTarget == "end") draft.endDateDraft = value else draft.dateDraft = value
            draft.datePickerTarget = null
            draft.clearEditError(field)
        },
    )
}

/** Keeps each date whole, and its dot beside it, when the dates wrap. */
private const val NO_BREAK_SPACE = '\u00A0'
