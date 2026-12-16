package app.tandemforactual.data.actual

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
    val next =
        if (mode == NextDate.ADVANCE) {
            ActualRecurrence.nextDateAfter(dateCondition["value"], currentDay ?: Day.parse(today()))
        } else {
            ActualRecurrence.nextDateFrom(dateCondition["value"], Day.parse(today()))
        } ?: return
    if (next == currentDay) return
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
