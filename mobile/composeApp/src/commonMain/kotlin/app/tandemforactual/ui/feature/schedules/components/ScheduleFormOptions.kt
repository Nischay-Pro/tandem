package app.tandemforactual.ui.feature.schedules.components

import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SelectorGroup

/**
 * The choices the schedule form offers, as id-name pairs; [liveAccounts] and [categoryGroups] let the account and
 * category pickers group them as the transaction form's do.
 */
internal class ScheduleFormOptions(
    val accounts: List<Pair<String, String>>,
    val payees: List<Pair<String, String>>,
    val categories: List<Pair<String, String>>,
    val liveAccounts: List<LiveAccountSummary> = emptyList(),
    val categoryGroups: List<SelectorGroup> = emptyList(),
)
