package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a monthly date on the 29th to 31st, or a yearly date on February 29, does in a month too short for it. */
enum class ShortMonths {
    /** Actual 26.11 and 26.12 skip the month. */
    SKIP,

    /** Actual 27.1 uses the month's last day. */
    LAST_DAY,
    ;

    companion object {
        /** The key a budget's schedule records carry on their date, which is Tandem's own and never sent to Actual. */
        const val MARK = "tandemShortMonths"

        /** The rule a schedule's date JSON text was marked with; skip when it isn't marked or isn't JSON. */
        fun markedInJson(dateJson: String): ShortMonths = markedIn(runCatching { Json.parseToJsonElement(dateJson) }.getOrNull())

        /** The rule a schedule record's date was marked with by the budget it came from; unmarked dates skip. */
        fun markedIn(date: JsonElement?): ShortMonths =
            if ((date as? JsonObject)?.get(MARK)?.let { (it as? JsonPrimitive)?.contentOrNull } == LAST_DAY.name) LAST_DAY else SKIP
    }
}

/** What this budget's server does in a short month, as its dates are computed while its release is still unknown. */
internal val ActualDatabase.rule get() = shortMonths ?: ShortMonths.SKIP

/** [rule] with the recurring dates of its conditions marked with the budget's rule. */
internal fun ShortMonths.markingRule(rule: JsonObject): JsonObject {
    val conditions = rule["conditions"] as? JsonArray ?: return rule
    val marked =
        conditions.map { condition ->
            val date = (condition as? JsonObject)?.takeIf { it["field"] == JsonPrimitive("date") }
            val value = date?.get("value")
            if (date == null || value == null) condition else JsonObject(date + ("value" to marking(value)))
        }
    return JsonObject(rule + ("conditions" to JsonArray(marked)))
}

/** The JSON text of a recurring date, marked with [this] rule, for a screen that shows dates before they are saved. */
fun ShortMonths.markDate(dateJson: String): String = marking(Json.parseToJsonElement(dateJson)).toString()

/** [date] marked with the budget's rule, so whatever shows or counts it follows that budget's server. */
internal fun ShortMonths.marking(date: JsonElement): JsonElement =
    if (this == ShortMonths.LAST_DAY && date is JsonObject && date["frequency"] != null) {
        JsonObject(date + (ShortMonths.MARK to JsonPrimitive(name)))
    } else {
        date
    }

/** Schedule [fields] from outside with their date free of the mark, so a mark never reaches a rule written to Actual. */
internal fun JsonObject.withoutDateMark(): JsonObject =
    this["date"]?.let { JsonObject(this + ("date" to it.withoutShortMonthsMark())) } ?: this

/** [date] without the mark, as a date is sent to Actual. */
internal fun JsonElement.withoutShortMonthsMark(): JsonElement = if (this is JsonObject) JsonObject(this - ShortMonths.MARK) else this
