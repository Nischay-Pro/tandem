package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.FULL_MONTH_NAME_PATTERN
import app.tandemforactual.ui.core.MONTH_NAME_REFERENCE_YEAR
import app.tandemforactual.ui.core.SHORT_MONTH_NAME_PATTERN
import platform.Foundation.NSDateFormatter

internal actual fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = appFormattingLocale()
    val template = if (abbreviated) "yMMM" else "yMMMM"
    return withDateFormatter("month:$locale:$template", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            setLocalizedDateFormatFromTemplate(template)
        }
    }) { it.stringFromDate(calendarDate(year, month, 1)) }
}

internal actual fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = appFormattingLocale()
    val template = if (abbreviated) SHORT_MONTH_NAME_PATTERN else FULL_MONTH_NAME_PATTERN
    return withDateFormatter("month-name:$locale:$template", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            setLocalizedDateFormatFromTemplate(template)
        }
    }) { it.stringFromDate(calendarDate(MONTH_NAME_REFERENCE_YEAR, month, 1)) }
}
