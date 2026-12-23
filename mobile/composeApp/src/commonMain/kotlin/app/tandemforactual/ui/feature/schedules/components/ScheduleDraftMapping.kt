package app.tandemforactual.ui.feature.schedules.components

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.AMOUNT_RANGE_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FREQUENCY_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POSTS_TRANSACTION_FIELD
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.ScheduleSeed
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
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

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

    val amounts = unsignedAmounts(schedule)
    return ScheduleDraftValues(
        name = schedule.name,
        amount = format(amounts.low),
        amountMax = amounts.high?.let(format).orEmpty(),
        amountRule = schedule.amountOp,
        outflow = amounts.outflow,
        accountId = schedule.accountId.orEmpty(),
        payeeId = schedule.payeeId.orEmpty(),
        categoryId = categoryId.orEmpty(),
        date = text(START_FIELD) ?: (dateValue as? JsonPrimitive)?.contentOrNull ?: schedule.nextDate,
        frequency = text(FREQUENCY_FIELD) ?: "once",
        interval = text("interval") ?: "1",
        patterns = schedulePatterns(config),
        skipWeekend = config?.get("skipWeekend")?.jsonPrimitive?.booleanOrNull ?: false,
        weekendMode = text("weekendSolveMode") ?: "after",
        endMode = text("endMode") ?: "never",
        endOccurrences = text("endOccurrences") ?: "12",
        endDate = text("endDate") ?: schedule.nextDate,
        postsTransaction = schedule.postsTransaction,
    )
}

private class UnsignedAmounts(
    val outflow: Boolean,
    val low: Long,
    val high: Long?,
)

private fun unsignedAmounts(schedule: LiveScheduleSummary): UnsignedAmounts {
    val range = schedule.amountRangeMinor
    if (range == null) {
        val single = schedule.amountMinor ?: 0L
        return UnsignedAmounts(outflow = single <= 0, abs(single), null)
    }
    // Actual can keep the larger end first.
    val low = minOf(range.first, range.second)
    val high = maxOf(range.first, range.second)
    return if (high <= 0) UnsignedAmounts(outflow = true, abs(high), abs(low)) else UnsignedAmounts(outflow = false, low, high)
}

private fun schedulePatterns(config: JsonObject?): List<SchedulePattern> =
    (config?.get("patterns") as? JsonArray).orEmpty().mapNotNull { element ->
        val pattern = element as? JsonObject ?: return@mapNotNull null
        val type = pattern[TYPE_FIELD]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        pattern[VALUE_FIELD]?.jsonPrimitive?.intOrNull?.let { SchedulePattern(type, it) }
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

/** The typed amounts as saved: without signs, except a range from below zero up to zero or more, which keeps them. */
internal fun ScheduleEditDraft.savedAmounts(
    amountMinor: Long?,
    amountMaxMinor: Long?,
): Pair<Long?, Long?> {
    val crossesZero = amountRuleDraft == IS_BETWEEN_OPERATOR && (amountMinor ?: 0) < 0 && (amountMaxMinor ?: -1) >= 0
    return if (crossesZero) amountMinor to amountMaxMinor else amountMinor?.let(::abs) to amountMaxMinor?.let(::abs)
}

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
