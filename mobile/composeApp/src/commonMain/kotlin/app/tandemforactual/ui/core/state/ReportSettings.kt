package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Report choices kept on this device: the net worth range, and the custom report view switches each budget has on. */
internal interface ReportSettings {
    var reportsNetWorthRange: String

    /** The custom report view switches turned on, as "budget:view" entries, kept per budget as Actual keeps them. */
    var reportsViews: String
}

internal class ReportSettingsState : ReportSettings {
    override var reportsNetWorthRange by mutableStateOf(ReportRangePreset.ALL_TIME.name)
    override var reportsViews by mutableStateOf("")
}

internal fun ReportSettings.reportPreferences(): Map<String, String> =
    mapOf(
        "reportsNetWorthRange" to reportsNetWorthRange,
        "reportsViews" to reportsViews,
    )

internal fun ReportSettings.restoreReportSettings(saved: Map<String, String>) {
    reportsNetWorthRange = saved.restoredString("reportsNetWorthRange", reportsNetWorthRange)
    reportsViews = saved.restoredString("reportsViews", reportsViews)
}
