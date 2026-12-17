package app.tandemforactual.data.store

import app.tandemforactual.data.flow.reportTimeFrame
import app.tandemforactual.data.formula.field
import kotlin.math.floor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * One named line a balance forecast card compares, as Actual 26.12 saves it in `series`. [accounts] is null when the line
 * covers every account, schedules without an account included. [name] is as saved, blank when the line wasn't named.
 */
data class BalanceForecastSeries(
    val id: String,
    val name: String,
    val accounts: List<String>?,
    val conditions: JsonArray,
    val conditionsOp: String?,
)

/**
 * A balance forecast card's settings as Actual saves them. [timeFrame] is null when the card saves none, and
 * [startDate] and [endDate] are the older fields Actual 26.12 falls back on then. [accounts] is null when the card
 * hasn't picked any. [conditions] leaves out named filters, as Actual's forecast does, while [filtered] says whether the
 * card saves any filter at all. [series] and [monthsFromToday] are what Actual 26.12 added.
 */
data class BalanceForecastCardMeta(
    val timeFrame: JsonObject?,
    val startDate: String?,
    val endDate: String?,
    val accounts: List<String>?,
    val conditions: JsonArray,
    val conditionsOp: String?,
    val filtered: Boolean,
    val daily: Boolean,
    val zeroBased: Boolean,
    val trackingBudget: Boolean,
    val series: List<BalanceForecastSeries>,
    val monthsFromToday: Int?,
)

internal fun balanceForecastCardMeta(meta: JsonObject?): BalanceForecastCardMeta {
    val saved = meta ?: JsonObject(emptyMap())
    val dates = reportTimeFrame(JsonObject(DATE_FIELDS.mapNotNull { (key, name) -> saved[name]?.let { key to it } }.toMap()))
    return BalanceForecastCardMeta(
        timeFrame = (saved["timeFrame"] as? JsonObject)?.let(::reportTimeFrame),
        startDate = dates.field("start"),
        endDate = dates.field("end"),
        accounts = ids(saved["accounts"]),
        conditions = unnamed(saved["conditions"]),
        conditionsOp = saved.field("conditionsOp"),
        filtered = (saved["conditions"] as? JsonArray).orEmpty().isNotEmpty(),
        daily = saved.field("granularity") == "Daily",
        zeroBased = saved.field("yAxisBase") == "Zero-Based",
        trackingBudget = saved.field("source") == "tracking-budget",
        series = (saved["series"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::forecastSeries) },
        monthsFromToday = (saved["monthsFromToday"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.let(::wholeMonths),
    )
}

private fun forecastSeries(saved: JsonObject): BalanceForecastSeries =
    BalanceForecastSeries(
        id = saved.field("id").orEmpty(),
        name = saved.text("name").orEmpty(),
        accounts = ids(saved["accounts"]),
        conditions = unnamed(saved["conditions"]),
        conditionsOp = saved.field("conditionsOp"),
    )

/** Actual only starts a forecast today for a whole, positive number of months. */
private fun wholeMonths(saved: Double): Int? = saved.takeIf { it > 0.0 && it <= Int.MAX_VALUE && it == floor(it) }?.toInt()

private fun ids(saved: JsonElement?): List<String>? =
    (saved as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull }

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull

private val DATE_FIELDS = listOf("start" to "startDate", "end" to "endDate")
