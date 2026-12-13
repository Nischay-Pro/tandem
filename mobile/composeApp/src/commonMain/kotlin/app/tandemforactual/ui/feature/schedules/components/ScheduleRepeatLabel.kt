package app.tandemforactual.ui.feature.schedules.components

import app.tandemforactual.ui.core.FREQUENCY_FIELD
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_sync_every_day
import app.tandemforactual.ui.generated.resources.bank_sync_every_week
import app.tandemforactual.ui.generated.resources.schedules_ordinal_1
import app.tandemforactual.ui.generated.resources.schedules_ordinal_10
import app.tandemforactual.ui.generated.resources.schedules_ordinal_11
import app.tandemforactual.ui.generated.resources.schedules_ordinal_12
import app.tandemforactual.ui.generated.resources.schedules_ordinal_13
import app.tandemforactual.ui.generated.resources.schedules_ordinal_14
import app.tandemforactual.ui.generated.resources.schedules_ordinal_15
import app.tandemforactual.ui.generated.resources.schedules_ordinal_16
import app.tandemforactual.ui.generated.resources.schedules_ordinal_17
import app.tandemforactual.ui.generated.resources.schedules_ordinal_18
import app.tandemforactual.ui.generated.resources.schedules_ordinal_19
import app.tandemforactual.ui.generated.resources.schedules_ordinal_2
import app.tandemforactual.ui.generated.resources.schedules_ordinal_20
import app.tandemforactual.ui.generated.resources.schedules_ordinal_21
import app.tandemforactual.ui.generated.resources.schedules_ordinal_22
import app.tandemforactual.ui.generated.resources.schedules_ordinal_23
import app.tandemforactual.ui.generated.resources.schedules_ordinal_24
import app.tandemforactual.ui.generated.resources.schedules_ordinal_25
import app.tandemforactual.ui.generated.resources.schedules_ordinal_26
import app.tandemforactual.ui.generated.resources.schedules_ordinal_27
import app.tandemforactual.ui.generated.resources.schedules_ordinal_28
import app.tandemforactual.ui.generated.resources.schedules_ordinal_29
import app.tandemforactual.ui.generated.resources.schedules_ordinal_3
import app.tandemforactual.ui.generated.resources.schedules_ordinal_30
import app.tandemforactual.ui.generated.resources.schedules_ordinal_31
import app.tandemforactual.ui.generated.resources.schedules_ordinal_4
import app.tandemforactual.ui.generated.resources.schedules_ordinal_5
import app.tandemforactual.ui.generated.resources.schedules_ordinal_6
import app.tandemforactual.ui.generated.resources.schedules_ordinal_7
import app.tandemforactual.ui.generated.resources.schedules_ordinal_8
import app.tandemforactual.ui.generated.resources.schedules_ordinal_9
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_days
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_month
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_months
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_weeks
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_year
import app.tandemforactual.ui.generated.resources.schedules_repeat_every_years
import app.tandemforactual.ui.generated.resources.schedules_repeat_last_day
import app.tandemforactual.ui.generated.resources.schedules_repeat_last_weekday
import app.tandemforactual.ui.generated.resources.schedules_repeat_monthly_on
import app.tandemforactual.ui.generated.resources.schedules_repeat_months_on
import app.tandemforactual.ui.generated.resources.schedules_repeat_nth_weekday
import app.tandemforactual.ui.generated.resources.schedules_repeat_once_on
import app.tandemforactual.ui.generated.resources.schedules_repeats
import app.tandemforactual.ui.generated.resources.schedules_weekday_friday
import app.tandemforactual.ui.generated.resources.schedules_weekday_monday
import app.tandemforactual.ui.generated.resources.schedules_weekday_saturday
import app.tandemforactual.ui.generated.resources.schedules_weekday_sunday
import app.tandemforactual.ui.generated.resources.schedules_weekday_thursday
import app.tandemforactual.ui.generated.resources.schedules_weekday_tuesday
import app.tandemforactual.ui.generated.resources.schedules_weekday_wednesday
import app.tandemforactual.ui.generated.resources.session_list_and
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private val WEEKDAY_NAMES =
    mapOf(
        "MO" to Res.string.schedules_weekday_monday,
        "TU" to Res.string.schedules_weekday_tuesday,
        "WE" to Res.string.schedules_weekday_wednesday,
        "TH" to Res.string.schedules_weekday_thursday,
        "FR" to Res.string.schedules_weekday_friday,
        "SA" to Res.string.schedules_weekday_saturday,
        "SU" to Res.string.schedules_weekday_sunday,
    )

private val ORDINALS =
    listOf(
        Res.string.schedules_ordinal_1,
        Res.string.schedules_ordinal_2,
        Res.string.schedules_ordinal_3,
        Res.string.schedules_ordinal_4,
        Res.string.schedules_ordinal_5,
        Res.string.schedules_ordinal_6,
        Res.string.schedules_ordinal_7,
        Res.string.schedules_ordinal_8,
        Res.string.schedules_ordinal_9,
        Res.string.schedules_ordinal_10,
        Res.string.schedules_ordinal_11,
        Res.string.schedules_ordinal_12,
        Res.string.schedules_ordinal_13,
        Res.string.schedules_ordinal_14,
        Res.string.schedules_ordinal_15,
        Res.string.schedules_ordinal_16,
        Res.string.schedules_ordinal_17,
        Res.string.schedules_ordinal_18,
        Res.string.schedules_ordinal_19,
        Res.string.schedules_ordinal_20,
        Res.string.schedules_ordinal_21,
        Res.string.schedules_ordinal_22,
        Res.string.schedules_ordinal_23,
        Res.string.schedules_ordinal_24,
        Res.string.schedules_ordinal_25,
        Res.string.schedules_ordinal_26,
        Res.string.schedules_ordinal_27,
        Res.string.schedules_ordinal_28,
        Res.string.schedules_ordinal_29,
        Res.string.schedules_ordinal_30,
        Res.string.schedules_ordinal_31,
    )

/** "1st" … "31st" for a day of the month; other numbers stay as digits. */
internal fun ordinal(n: Int): UiText = ORDINALS.getOrNull(n - 1)?.let { uiText(it) } ?: n.toString().asUiText()

private fun startDay(config: JsonObject): Int? {
    val start = config[START_FIELD]?.jsonPrimitive?.contentOrNull ?: return null
    return start.takeLast(2).toIntOrNull()
}

private fun weekdayWords(pattern: JsonObject): UiText {
    val name = WEEKDAY_NAMES[pattern[TYPE_FIELD]?.jsonPrimitive?.contentOrNull]?.let { uiText(it) } ?: "".asUiText()
    return when (val value = pattern[VALUE_FIELD]?.jsonPrimitive?.intOrNull ?: 1) {
        -1 -> uiText(Res.string.schedules_repeat_last_weekday, name)
        else -> uiText(Res.string.schedules_repeat_nth_weekday, ordinal(value), name)
    }
}

private fun List<UiText>.joinedWithAnd(): UiText = reduce { joined, next -> uiText(Res.string.session_list_and, joined, next) }

private val EVERY_UNIT =
    mapOf(
        "daily" to (Res.string.bank_sync_every_day to Res.plurals.schedules_repeat_every_days),
        "weekly" to (Res.string.bank_sync_every_week to Res.plurals.schedules_repeat_every_weeks),
        "yearly" to (Res.string.schedules_repeat_every_year to Res.plurals.schedules_repeat_every_years),
    )

private fun everyWords(
    frequency: String?,
    interval: Int,
): UiText {
    val (one, many) = EVERY_UNIT[frequency] ?: (Res.string.schedules_repeat_every_month to Res.plurals.schedules_repeat_every_months)
    return if (interval == 1) uiText(one) else pluralUiText(many, interval, interval)
}

/** A schedule's date rule in words, such as "Every 2 weeks" or "Every month on the 1st Friday and 3rd Friday". */
internal fun scheduleRepeatLabel(dateJson: String): UiText {
    val value = runCatching { Json.parseToJsonElement(dateJson) }.getOrNull()
    if (value is JsonPrimitive) return uiText(Res.string.schedules_repeat_once_on, formatLiveDate(value.contentOrNull))
    val config = value as? JsonObject ?: return uiText(Res.string.schedules_repeats)
    val interval = config["interval"]?.jsonPrimitive?.intOrNull ?: 1
    val frequency = config[FREQUENCY_FIELD]?.jsonPrimitive?.contentOrNull
    val every = everyWords(frequency, interval)
    if (frequency != "monthly") return every
    val patterns = (config["patterns"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val days =
        patterns
            .filter {
                it[TYPE_FIELD]?.jsonPrimitive?.contentOrNull == "day"
            }.mapNotNull { it[VALUE_FIELD]?.jsonPrimitive?.intOrNull }
    val weekdays = patterns.filter { it[TYPE_FIELD]?.jsonPrimitive?.contentOrNull != "day" }
    val on =
        when {
            weekdays.isNotEmpty() -> weekdays.map(::weekdayWords).joinedWithAnd()
            days.isNotEmpty() -> days.map { if (it == -1) uiText(Res.string.schedules_repeat_last_day) else ordinal(it) }.joinedWithAnd()
            else -> startDay(config)?.let(::ordinal) ?: return every
        }
    return if (interval == 1) {
        uiText(Res.string.schedules_repeat_monthly_on, on)
    } else {
        pluralUiText(Res.plurals.schedules_repeat_months_on, interval, interval, on)
    }
}
