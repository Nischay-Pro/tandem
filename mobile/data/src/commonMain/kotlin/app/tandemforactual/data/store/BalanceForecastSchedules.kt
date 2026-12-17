package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualRecurrence
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.actual.EARLY_PAYMENT_DAYS
import app.tandemforactual.data.actual.RecurConfig
import app.tandemforactual.data.actual.isIsoDate
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** Where Actual's forecast puts a schedule that has no account: it only counts toward a forecast over every account. */
internal const val UNASSIGNED_ACCOUNT = "__unassigned_schedule__"

/**
 * An open schedule as Actual's forecast reads it (`normalizeSchedule`): its account, payee, amount and date, from the
 * schedule or else its rule's conditions. A range of amounts forecasts their average. [exactDate] and [postsTransaction]
 * say how early a payment can be made and still count for an occurrence.
 */
internal class ForecastSchedule(
    val id: String,
    val nextDate: String?,
    val exactDate: Boolean,
    val postsTransaction: Boolean,
    val payee: String?,
    val account: String,
    val amount: Long,
    val date: JsonElement,
)

/** The open schedules a forecast can project: completed ones and ones without an amount or a date are left out. */
internal fun forecastSchedules(
    schedules: List<JsonObject>,
    rules: List<JsonObject>,
): List<ForecastSchedule> {
    val byId = rules.associateBy { it.field("id") }
    return schedules.filter { it.flag("completed") != true }.mapNotNull { forecastSchedule(it, byId[it.field("rule")]) }
}

private fun forecastSchedule(
    schedule: JsonObject,
    rule: JsonObject?,
): ForecastSchedule? {
    val conditions = (rule?.get("conditions") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    fun find(
        ops: Set<String>,
        vararg fields: String,
    ): JsonObject? = fields.firstNotNullOfOrNull { name -> conditions.firstOrNull { it.field("op") in ops && it.field("field") == name } }

    val amount = schedule["amount"].present() ?: find(AMOUNT_OPS, "amount")?.get("value").present()
    val date = schedule["date"].present() ?: find(DATE_OPS, "date")?.get("value").present()
    if (amount == null || date == null) return null
    return ForecastSchedule(
        id = schedule.field("id").orEmpty(),
        nextDate = schedule.field("next_date"),
        exactDate = conditions.firstOrNull { it.field("field") == "date" }?.field("op") == "is",
        postsTransaction = schedule.flag("posts_transaction") == true,
        payee = schedule.field("payee") ?: find(IS, "payee", "description")?.field("value"),
        account = schedule.field("account") ?: find(IS, "account", "acct")?.field("value") ?: UNASSIGNED_ACCOUNT,
        amount = scheduledAmount(amount),
        date = date,
    )
}

private fun JsonElement?.present(): JsonElement? = takeIf { it != null && it !is JsonNull }

/** `getScheduledAmount`: an amount as it is, or the average of a range rounded as JavaScript rounds. */
private fun scheduledAmount(amount: JsonElement): Long {
    if (amount is JsonPrimitive) return amount.doubleOrNull?.toLong() ?: 0L
    val range = amount as? JsonObject
    val low = (range?.get("num1") as? JsonPrimitive)?.doubleOrNull
    val high = (range?.get("num2") as? JsonPrimitive)?.doubleOrNull
    return if (low == null || high == null) 0L else jsMathRound((low + high) / 2).toLong()
}

/**
 * `getFutureOccurrenceDates`: a one-off date up to [end], or from the schedule's next date every later occurrence up to
 * [end]. The next date counts even when it's past [end] or already gone; the forecast drops what falls outside its days.
 */
internal fun forecastOccurrenceDates(
    schedule: ForecastSchedule,
    end: String,
): List<String> {
    val date = schedule.date
    if (date is JsonPrimitive) return listOfNotNull(date.content.takeIf { isIsoDate(it) && it <= end })
    val next = schedule.nextDate?.takeIf(::isIsoDate) ?: return emptyList()
    val config = (date as? JsonObject)?.takeIf { it["frequency"] != null }?.let(RecurConfig::parse) ?: return emptyList()
    val last = Day.parse(end)
    val dates = mutableListOf(next)
    val seen = hashSetOf(next)
    var day = Day.parse(next)
    var iterations = 0
    while (day <= last && iterations < MAX_OCCURRENCE_STEPS) {
        iterations++
        val found = ActualRecurrence.nextDate(config, day)?.takeIf { it <= last } ?: break
        if (seen.add(found.toString())) {
            dates += found.toString()
            day = found.plus(1)
        } else {
            day = day.plus(1)
        }
    }
    return dates
}

/**
 * `isScheduleOccurrencePosted`: a transaction linked to the schedule was made on the occurrence's date, or up to two days
 * before for a schedule whose date is approximate and that doesn't post its own transactions.
 */
internal fun forecastOccurrencePosted(
    schedule: ForecastSchedule,
    occurrence: String,
    linked: List<String>,
): Boolean {
    val from = if (schedule.exactDate || schedule.postsTransaction) occurrence else ActualDates.addDays(occurrence, -EARLY_PAYMENT_DAYS)
    return linked.any { it in from..occurrence }
}

private val IS = setOf("is")
private val AMOUNT_OPS = setOf("is", "isapprox", "isbetween")
private val DATE_OPS = setOf("is", "isapprox")
private const val MAX_OCCURRENCE_STEPS = 10_000
