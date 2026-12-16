package app.tandemforactual.ui.feature.schedules.components

import app.tandemforactual.data.actual.MAX_REPEAT_INTERVAL
import app.tandemforactual.data.actual.MAX_SCHEDULE_NAME_LENGTH
import app.tandemforactual.data.actual.MAX_SCHEDULE_OCCURRENCES
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.parseIsoDate
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_error_account_missing
import app.tandemforactual.ui.generated.resources.schedules_error_amount_invalid
import app.tandemforactual.ui.generated.resources.schedules_error_amount_out_of_range
import app.tandemforactual.ui.generated.resources.schedules_error_end_date_before_start
import app.tandemforactual.ui.generated.resources.schedules_error_end_date_invalid
import app.tandemforactual.ui.generated.resources.schedules_error_interval_invalid
import app.tandemforactual.ui.generated.resources.schedules_error_maximum_below_minimum
import app.tandemforactual.ui.generated.resources.schedules_error_maximum_invalid
import app.tandemforactual.ui.generated.resources.schedules_error_name_missing
import app.tandemforactual.ui.generated.resources.schedules_error_name_too_long
import app.tandemforactual.ui.generated.resources.schedules_error_payee_missing
import app.tandemforactual.ui.generated.resources.schedules_error_repeats_invalid
import app.tandemforactual.ui.generated.resources.schedules_error_start_date_invalid
import org.jetbrains.compose.resources.StringResource

/** A field the form flags, with the problem shown under it. */
internal data class ScheduleDraftError(
    val field: String,
    val problem: ScheduleDraftProblem,
)

/** Why the schedule form can't be saved yet, with the message shown for it. */
internal enum class ScheduleDraftProblem(
    val message: StringResource,
) {
    NAME_MISSING(Res.string.schedules_error_name_missing),
    NAME_TOO_LONG(Res.string.schedules_error_name_too_long),
    AMOUNT_INVALID(Res.string.schedules_error_amount_invalid),
    AMOUNT_OUT_OF_RANGE(Res.string.schedules_error_amount_out_of_range),
    MAXIMUM_INVALID(Res.string.schedules_error_maximum_invalid),
    MAXIMUM_BELOW_MINIMUM(Res.string.schedules_error_maximum_below_minimum),
    ACCOUNT_MISSING(Res.string.schedules_error_account_missing),
    PAYEE_MISSING(Res.string.schedules_error_payee_missing),
    INTERVAL_INVALID(Res.string.schedules_error_interval_invalid),
    START_DATE_INVALID(Res.string.schedules_error_start_date_invalid),
    REPEATS_INVALID(Res.string.schedules_error_repeats_invalid),
    END_DATE_INVALID(Res.string.schedules_error_end_date_invalid),
    END_DATE_BEFORE_START(Res.string.schedules_error_end_date_before_start),
}

/** What's wrong with a typed amount, such as too many decimals for the budget's currency; null while empty or valid. */
internal fun typedAmountProblem(
    text: String,
    displaySettings: BudgetDisplaySettings?,
): UiText? =
    if (text.isBlank() || parseAmountMinorUnits(text, displaySettings) != null) {
        null
    } else {
        transactionAmountInputError(text, displaySettings)
    }

/** The first problem with the draft, checked in the order the fields appear. */
internal fun ScheduleEditDraft.validationError(
    amountMinor: Long?,
    amountMaxMinor: Long?,
    nameRequired: Boolean,
): ScheduleDraftError? =
    nameError(nameRequired)
        ?: amountError(amountMinor, amountMaxMinor)
        ?: partyError()
        ?: repeatError()

private fun ScheduleEditDraft.nameError(nameRequired: Boolean): ScheduleDraftError? =
    when {
        nameRequired && nameDraft.isBlank() -> ScheduleDraftError(NAME_FIELD, ScheduleDraftProblem.NAME_MISSING)
        nameDraft.trim().length > MAX_SCHEDULE_NAME_LENGTH -> ScheduleDraftError(NAME_FIELD, ScheduleDraftProblem.NAME_TOO_LONG)
        else -> null
    }

private fun ScheduleEditDraft.amountError(
    amountMinor: Long?,
    amountMaxMinor: Long?,
): ScheduleDraftError? {
    val range = amountRuleDraft == IS_BETWEEN_OPERATOR
    return when {
        amountMinor == null -> {
            ScheduleDraftError(AMOUNT_FIELD, ScheduleDraftProblem.AMOUNT_INVALID)
        }

        amountMinor !in lowestAmount()..MAX_TRANSACTION_AMOUNT_MINOR_UNITS -> {
            ScheduleDraftError(AMOUNT_FIELD, ScheduleDraftProblem.AMOUNT_OUT_OF_RANGE)
        }

        !range -> {
            null
        }

        amountMaxMinor == null -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.MAXIMUM_INVALID)
        }

        amountMaxMinor !in 0..MAX_TRANSACTION_AMOUNT_MINOR_UNITS -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.AMOUNT_OUT_OF_RANGE)
        }

        amountMinor > amountMaxMinor -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.MAXIMUM_BELOW_MINIMUM)
        }

        else -> {
            null
        }
    }
}

private fun ScheduleEditDraft.partyError(): ScheduleDraftError? =
    when {
        accountIdDraft.isBlank() -> ScheduleDraftError(ACCOUNT_FIELD, ScheduleDraftProblem.ACCOUNT_MISSING)
        payeeIdDraft.isBlank() -> ScheduleDraftError(PAYEE_FIELD, ScheduleDraftProblem.PAYEE_MISSING)
        else -> null
    }

private fun ScheduleEditDraft.repeatError(): ScheduleDraftError? {
    val interval = intervalDraft.toIntOrNull()
    val repeats = frequencyDraft != "once"
    return when {
        repeats && (interval == null || interval !in 1..MAX_REPEAT_INTERVAL.toInt()) -> {
            ScheduleDraftError("interval", ScheduleDraftProblem.INTERVAL_INVALID)
        }

        parseIsoDate(dateDraft) == null -> {
            ScheduleDraftError("startDate", ScheduleDraftProblem.START_DATE_INVALID)
        }

        repeats -> {
            endError()
        }

        else -> {
            null
        }
    }
}

private fun ScheduleEditDraft.endError(): ScheduleDraftError? {
    val occurrences = endOccurrencesDraft.toIntOrNull()
    val endsOnDate = endModeDraft == "on_date"
    return when {
        endModeDraft == "after_n_occurrences" && (occurrences == null || occurrences !in 1..MAX_SCHEDULE_OCCURRENCES.toInt()) -> {
            ScheduleDraftError("occurrences", ScheduleDraftProblem.REPEATS_INVALID)
        }

        endsOnDate && parseIsoDate(endDateDraft) == null -> {
            ScheduleDraftError("endDate", ScheduleDraftProblem.END_DATE_INVALID)
        }

        endsOnDate && endDateDraft < dateDraft -> {
            ScheduleDraftError("endDate", ScheduleDraftProblem.END_DATE_BEFORE_START)
        }

        else -> {
            null
        }
    }
}

// Keep in sync with ActualScheduleEdits.MAX_SCHEDULE_AMOUNT.
private fun ScheduleEditDraft.lowestAmount(): Long = if (amountRuleDraft == IS_BETWEEN_OPERATOR) -MAX_TRANSACTION_AMOUNT_MINOR_UNITS else 0
