package app.tandemforactual.ui.core.state

internal enum class ReportRangePreset(
    val monthCount: Int?,
) {
    LAST_3_MONTHS(monthCount = 3),
    LAST_6_MONTHS(monthCount = 6),
    LAST_12_MONTHS(monthCount = 12),
    LAST_3_YEARS(monthCount = 36),
    ALL_TIME(monthCount = null),
    YEAR_TO_DATE(monthCount = null),
    LAST_YEAR(monthCount = null),
}
