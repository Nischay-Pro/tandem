package app.tandemforactual.ui.feature.schedules.components

/** The choices the schedule form offers, as id-name pairs. */
internal class ScheduleFormOptions(
    val accounts: List<Pair<String, String>>,
    val payees: List<Pair<String, String>>,
    val categories: List<Pair<String, String>>,
)
