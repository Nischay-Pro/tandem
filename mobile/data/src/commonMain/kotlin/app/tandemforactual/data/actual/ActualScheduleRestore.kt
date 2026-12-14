package app.tandemforactual.data.actual

/** The error code of a schedule restore refused because the schedule or its rule changed after the delete. */
const val SCHEDULE_RESTORE_CHANGED = "schedule_restore_changed"

/** The error code of a schedule restore refused because another schedule now has its name. */
const val SCHEDULE_RESTORE_NAME_TAKEN = "schedule_restore_name_taken"

private const val NOT_RESTORABLE = "This schedule changed after it was deleted, so undo can’t bring it back exactly"

/**
 * Undoes this device's [ActualScheduleEdits.delete] with the same ids, bringing back the schedule and its rule as they
 * were. Refused, changing nothing, unless this device deleted both together and nothing has written them since.
 */
fun ActualScheduleEdits.restore(id: String) =
    writer.batch {
        val schedule = db.first("SELECT name, rule, tombstone FROM schedules WHERE id = ?", id) ?: fail(SCHEDULE_MISSING)
        val ruleId = schedule["rule"] as String
        val rule = db.first("SELECT tombstone FROM rules WHERE id = ?", ruleId)
        val deleted = db.lastWriteTo("schedules", id, "tombstone")?.let(ActualTimestamp::parse)
        val ruleDeleted = db.lastWriteTo("rules", ruleId, "tombstone")?.let(ActualTimestamp::parse)
        val node = writer.clock.clock.timestamp.node
        val together = deleted?.node == node && ruleDeleted?.node == node && deleted?.millis == ruleDeleted?.millis
        if (!truthy(schedule["tombstone"]) || !truthy(rule?.get("tombstone")) || !together) fail(NOT_RESTORABLE, SCHEDULE_RESTORE_CHANGED)
        val name = (schedule["name"] as String?)?.trim()
        if (name != null && schedules().nameTaken(id, name)) fail(SCHEDULE_NAME_TAKEN, SCHEDULE_RESTORE_NAME_TAKEN)
        writer.update("rules", ruleId, mapOf("tombstone" to 0L))
        writer.update("schedules", id, mapOf("tombstone" to 0L))
    }
