package app.tandemforactual.data.store

/** What a check found: the [alert] to show, if any, and what to save under [key] as announced just before showing it. */
class CheckedAlert(
    val alert: LocalAlert?,
    private val key: String,
    private val announced: String,
) {
    /** Saves what is now announced and hands back the alert, which must then be shown. */
    suspend fun record(preferences: AppPreferencesStore): LocalAlert? {
        preferences.putValue(key, announced)
        return alert
    }
}
