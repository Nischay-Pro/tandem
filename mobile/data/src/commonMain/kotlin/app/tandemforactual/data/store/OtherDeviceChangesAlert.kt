package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ChangeSet

/**
 * Edits other devices made to the budget since the last check, named by the device names set on Household. Actual
 * doesn't record which person made an edit, only which device, so a person's own second device counts too. The first
 * check only notes the newest edit, so turning this on doesn't announce old ones.
 */
suspend fun otherDeviceChangesAlert(
    preferences: AppPreferencesStore,
    budgetId: String,
    thisDevice: String,
    changes: List<ChangeSet>,
    deviceNames: Map<String, String>,
): LocalAlert? {
    val key = "internal:announced-changes:$budgetId"
    val seen = preferences.read()[key]?.toLongOrNull()
    val newest = changes.maxOfOrNull { it.millis }
    if (newest != null && newest > (seen ?: Long.MIN_VALUE)) preferences.putValue(key, newest.toString())
    if (seen == null) return null
    val fresh = changes.filter { it.millis > seen && it.node != thisDevice }
    if (fresh.isEmpty()) return null
    val devices = fresh.map { it.node }.distinct()
    val edits = if (fresh.size == 1) "a change" else "${fresh.size} changes"
    val message =
        if (devices.size == 1) {
            "${deviceNames[devices.single()]?.takeIf { it.isNotBlank() } ?: "Another device"} made $edits to the budget."
        } else {
            "${devices.size} other devices made $edits to the budget."
        }
    return LocalAlert(AlertKind.OTHER_DEVICE_CHANGES, "Budget changed on another device", message)
}
