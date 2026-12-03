package app.tandemforactual.ui.core.state

internal enum class ReportRangePreset(
    val monthCount: Int?,
) {
    LAST_3_MONTHS(3),
    LAST_6_MONTHS(6),
    LAST_12_MONTHS(12),
    LAST_3_YEARS(36),
    ALL_TIME(null),
    YEAR_TO_DATE(null),
    LAST_YEAR(null),
}
