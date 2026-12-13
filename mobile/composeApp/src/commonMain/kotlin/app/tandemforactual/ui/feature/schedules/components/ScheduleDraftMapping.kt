package app.tandemforactual.ui.feature.schedules.components

import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.AMOUNT_RANGE_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FREQUENCY_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POSTS_TRANSACTION_FIELD
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.format.parseIsoDate
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.ScheduleSeed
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
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

// Keep in sync with ActualScheduleEdits.MAX_SCHEDULE_AMOUNT.

private val RECUR_KEYS =
    setOf(FREQUENCY_FIELD, "interval", START_FIELD, "patterns", "skipWeekend", "weekendSolveMode", "endMode", "endOccurrences", "endDate")

/** The form filled from an existing schedule, with [categoryId] read from its rule. */
internal fun scheduleDraftValues(
    schedule: LiveScheduleSummary,
    dateValue: JsonElement?,
    categoryId: String?,
    format: (Long) -> String,
): ScheduleDraftValues {
    val config = dateValue as? JsonObject

    fun text(key: String) = config?.get(key)?.jsonPrimitive?.contentOrNull

    val range = schedule.amountRangeMinor
    val single = schedule.amountMinor ?: 0L
    val outflow = if (range != null) range.second <= 0 else single <= 0
    val (low, high) = range?.let { if (outflow) abs(it.second) to abs(it.first) else it } ?: (abs(single) to null)
    return ScheduleDraftValues(
        name = schedule.name,
        amount = format(low),
        amountMax = high?.let(format).orEmpty(),
        amountRule = schedule.amountOp,
        outflow = outflow,
        accountId = schedule.accountId.orEmpty(),
        payeeId = schedule.payeeId.orEmpty(),
        categoryId = categoryId.orEmpty(),
        date = text(START_FIELD) ?: (dateValue as? JsonPrimitive)?.contentOrNull ?: schedule.nextDate,
        frequency = text(FREQUENCY_FIELD) ?: "once",
        interval = text("interval") ?: "1",
        patterns =
            (config?.get("patterns") as? JsonArray).orEmpty().mapNotNull { element ->
                val pattern = element as? JsonObject ?: return@mapNotNull null
                val type = pattern[TYPE_FIELD]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                pattern[VALUE_FIELD]?.jsonPrimitive?.intOrNull?.let { SchedulePattern(type, it) }
            },
        skipWeekend = config?.get("skipWeekend")?.jsonPrimitive?.booleanOrNull ?: false,
        weekendMode = text("weekendSolveMode") ?: "after",
        endMode = text("endMode") ?: "never",
        endOccurrences = text("endOccurrences") ?: "12",
        endDate = text("endDate") ?: schedule.nextDate,
        postsTransaction = schedule.postsTransaction,
    )
}

/** A new monthly schedule filled from a transaction, as Actual starts one from the transactions it was made from. */
internal fun scheduleDraftValues(
    seed: ScheduleSeed,
    format: (Long) -> String,
): ScheduleDraftValues =
    ScheduleDraftValues(
        amount = format(abs(seed.amountMinor)),
        outflow = seed.amountMinor <= 0,
        accountId = seed.accountId,
        payeeId = seed.payeeId,
        categoryId = seed.categoryId,
        date = seed.date,
        endDate = seed.date,
    )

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

/** The first problem with the draft, checked in the order the fields appear. */
internal fun ScheduleEditDraft.validationError(
    amountMinor: Long?,
    amountMaxMinor: Long?,
    nameRequired: Boolean,
): ScheduleDraftError? {
    val interval = intervalDraft.toIntOrNull()
    val occurrences = endOccurrencesDraft.toIntOrNull()
    val repeats = frequencyDraft != "once"
    return when {
        nameRequired && nameDraft.isBlank() -> {
            ScheduleDraftError(NAME_FIELD, ScheduleDraftProblem.NAME_MISSING)
        }

        nameDraft.trim().length > 100 -> {
            ScheduleDraftError(NAME_FIELD, ScheduleDraftProblem.NAME_TOO_LONG)
        }

        amountMinor == null -> {
            ScheduleDraftError(AMOUNT_FIELD, ScheduleDraftProblem.AMOUNT_INVALID)
        }

        amountMinor !in lowestAmount()..MAX_TRANSACTION_AMOUNT_MINOR_UNITS -> {
            ScheduleDraftError(AMOUNT_FIELD, ScheduleDraftProblem.AMOUNT_OUT_OF_RANGE)
        }

        amountRuleDraft == IS_BETWEEN_OPERATOR && amountMaxMinor == null -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.MAXIMUM_INVALID)
        }

        amountRuleDraft == IS_BETWEEN_OPERATOR &&
            amountMaxMinor != null &&
            amountMaxMinor !in 0..MAX_TRANSACTION_AMOUNT_MINOR_UNITS -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.AMOUNT_OUT_OF_RANGE)
        }

        amountRuleDraft == IS_BETWEEN_OPERATOR && amountMinor > amountMaxMinor!! -> {
            ScheduleDraftError("maximum", ScheduleDraftProblem.MAXIMUM_BELOW_MINIMUM)
        }

        accountIdDraft.isBlank() -> {
            ScheduleDraftError(ACCOUNT_FIELD, ScheduleDraftProblem.ACCOUNT_MISSING)
        }

        payeeIdDraft.isBlank() -> {
            ScheduleDraftError(PAYEE_FIELD, ScheduleDraftProblem.PAYEE_MISSING)
        }

        repeats && (interval == null || interval !in 1..999) -> {
            ScheduleDraftError("interval", ScheduleDraftProblem.INTERVAL_INVALID)
        }

        parseIsoDate(dateDraft) == null -> {
            ScheduleDraftError("startDate", ScheduleDraftProblem.START_DATE_INVALID)
        }

        repeats && endModeDraft == "after_n_occurrences" && (occurrences == null || occurrences !in 1..100_000) -> {
            ScheduleDraftError("occurrences", ScheduleDraftProblem.REPEATS_INVALID)
        }

        repeats && endModeDraft == "on_date" && parseIsoDate(endDateDraft) == null -> {
            ScheduleDraftError("endDate", ScheduleDraftProblem.END_DATE_INVALID)
        }

        repeats && endModeDraft == "on_date" && endDateDraft < dateDraft -> {
            ScheduleDraftError("endDate", ScheduleDraftProblem.END_DATE_BEFORE_START)
        }

        else -> {
            null
        }
    }
}

/** The typed amounts as saved: without signs, except a range from below zero up to zero or more, which keeps them. */
internal fun ScheduleEditDraft.savedAmounts(
    amountMinor: Long?,
    amountMaxMinor: Long?,
): Pair<Long?, Long?> {
    val crossesZero = amountRuleDraft == IS_BETWEEN_OPERATOR && (amountMinor ?: 0) < 0 && (amountMaxMinor ?: -1) >= 0
    return if (crossesZero) amountMinor to amountMaxMinor else amountMinor?.let(::abs) to amountMaxMinor?.let(::abs)
}

private fun ScheduleEditDraft.lowestAmount(): Long = if (amountRuleDraft == IS_BETWEEN_OPERATOR) -MAX_TRANSACTION_AMOUNT_MINOR_UNITS else 0

/** The date rule Actual stores: a plain date, or a recurring config keeping any keys this form doesn't edit. */
internal fun ScheduleEditDraft.dateRule(previous: JsonObject?): JsonElement {
    if (frequencyDraft == "once") return JsonPrimitive(dateDraft)
    return buildJsonObject {
        previous?.forEach { (key, value) -> if (key !in RECUR_KEYS) put(key, value) }
        put(FREQUENCY_FIELD, frequencyDraft)
        put("interval", intervalDraft.toIntOrNull() ?: 1)
        put(START_FIELD, dateDraft)
        put(
            "patterns",
            buildJsonArray {
                if (frequencyDraft == "monthly") {
                    patternsDraft.forEach { pattern ->
                        add(
                            buildJsonObject {
                                put(TYPE_FIELD, pattern.type)
                                put(VALUE_FIELD, pattern.value)
                            },
                        )
                    }
                }
            },
        )
        put("skipWeekend", skipWeekendDraft)
        put("weekendSolveMode", weekendModeDraft)
        put("endMode", endModeDraft)
        if (endModeDraft == "after_n_occurrences") put("endOccurrences", endOccurrencesDraft.toIntOrNull() ?: 1)
        if (endModeDraft == "on_date") put("endDate", endDateDraft)
    }
}

/** The fields sent to Actual, with the amount signed by direction unless a range already crosses zero; a new schedule leaves out an empty name and category. */
internal fun ScheduleEditDraft.scheduleFields(
    previousDate: JsonObject?,
    amountMinor: Long,
    amountMaxMinor: Long?,
    creating: Boolean,
): JsonObject =
    buildJsonObject {
        val name = nameDraft.trim()
        if (!creating || name.isNotEmpty()) put(NAME_FIELD, name)
        put(ACCOUNT_ID_FIELD, accountIdDraft)
        put(PAYEE_ID_FIELD, payeeIdDraft)
        put(AMOUNT_OP_FIELD, amountRuleDraft)
        if (amountRuleDraft == IS_BETWEEN_OPERATOR) {
            val high = amountMaxMinor ?: amountMinor
            put(
                AMOUNT_RANGE_MINOR_FIELD,
                buildJsonObject {
                    val signed = !outflowDraft || amountMinor < 0
                    put(NUM1_FIELD, if (signed) amountMinor else -high)
                    put(NUM2_FIELD, if (signed) high else -amountMinor)
                },
            )
        } else {
            put(AMOUNT_MINOR_FIELD, if (outflowDraft) -amountMinor else amountMinor)
        }
        put(DATE_FIELD, dateRule(previousDate))
        when {
            categoryIdDraft.isNotBlank() -> put(CATEGORY_ID_FIELD, categoryIdDraft)
            !creating -> put(CATEGORY_ID_FIELD, JsonNull)
        }
        put(POSTS_TRANSACTION_FIELD, postsTransactionDraft)
    }
