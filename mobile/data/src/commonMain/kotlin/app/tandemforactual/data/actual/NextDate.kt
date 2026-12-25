package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal enum class NextDate { RESET, ADVANCE, REFRESH }

/**
 * `setNextDate`: RESET recomputes the base date after an edit, ADVANCE skips an occurrence, REFRESH follows today. A
 * reset stamps a time later than any skip, since a skip only shows while its stamp equals the base one.
 */
internal fun ActualScheduleEdits.setNextDate(
    id: String,
    conditions: List<JsonObject>,
    mode: NextDate,
) {
    val dateCondition = conditions.firstOrNull(::isDateCondition) ?: return
    val current = db.first("SELECT next_date FROM v_schedules WHERE id = ?", id)?.get("next_date") as Number?
    val currentDay = current?.let { Day.parse(ActualMonths.dateString(it.toLong())) }

    fun nextUnder(shortMonths: ShortMonths) =
        if (mode == NextDate.ADVANCE) {
            ActualRecurrence.nextDateAfter(dateCondition["value"], currentDay ?: Day.parse(today()), shortMonths)
        } else {
            ActualRecurrence.nextDateFrom(dateCondition["value"], Day.parse(today()), shortMonths)
        }
    val next = nextUnder(db.rule)?.takeUnless { it == currentDay || (mode != NextDate.RESET && unsure(::nextUnder)) } ?: return
    if (mode == NextDate.RESET && unsure(::nextUnder)) fail(UNKNOWN_RELEASE)
    if (mode == NextDate.RESET) {
        val row =
            db.first("SELECT id, base_next_date_ts, local_next_date_ts FROM schedules_next_date WHERE schedule_id = ?", id) ?: return
        val latest = listOf(row["base_next_date_ts"], row["local_next_date_ts"]).maxOf { (it as Number?)?.toLong() ?: 0L }
        writer.update(
            "schedules_next_date",
            row["id"] as String,
            linkedMapOf(
                "base_next_date" to ActualMonths.dateInt(next.toString()),
                "base_next_date_ts" to maxOf(writer.nowMillis(), latest + 1),
            ),
        )
    } else {
        setNextDateTo(id, next)
    }
}

internal const val UNKNOWN_RELEASE =
    "Tandem can't tell yet which Actual version your server runs, so it can't set this schedule's date. Try again once it is connected."

/**
 * Whether this budget's Actual release is unknown and [compute] would give a different answer under each rule. Such a
 * date is never stored: advancing leaves the stored date alone, and an edit or a new schedule is refused.
 */
internal fun <T> ActualScheduleEdits.unsure(compute: (ShortMonths) -> T): Boolean =
    db.shortMonths == null && compute(ShortMonths.SKIP) != compute(ShortMonths.LAST_DAY)

/** The first date of a new schedule's [value] from [from], under this budget's rule. */
internal fun ActualScheduleEdits.firstDate(
    value: JsonElement?,
    from: Day,
): Day? {
    fun under(shortMonths: ShortMonths) = ActualRecurrence.nextDateFrom(value, from, shortMonths)
    if (unsure(::under)) fail(UNKNOWN_RELEASE)
    return under(db.rule)
}

/** Moves the schedule's next date to [next] on this device, as advancing or refreshing it does. */
internal fun ActualScheduleEdits.setNextDateTo(
    id: String,
    next: Day,
) {
    val row = db.first("SELECT id, base_next_date_ts FROM schedules_next_date WHERE schedule_id = ?", id) ?: return
    writer.update(
        "schedules_next_date",
        row["id"] as String,
        linkedMapOf(
            "local_next_date" to ActualMonths.dateInt(next.toString()),
            "local_next_date_ts" to row["base_next_date_ts"],
        ),
    )
}

/** `allowAutoPostingToRunAgainToday`: lets the schedule service post a schedule saved after today's run. */
internal fun ActualScheduleEdits.allowAutoPostingToRunAgainToday() {
    db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
    db.execute("DELETE FROM tandem_prefs WHERE id = 'lastScheduleRun'")
}
