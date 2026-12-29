package app.tandemforactual.ui.feature.planning

import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.ui.core.DATE_LENGTH
import app.tandemforactual.ui.core.DAY_START
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatShortDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_biweekly
import app.tandemforactual.ui.generated.resources.paycheck_from_schedule
import app.tandemforactual.ui.generated.resources.paycheck_irregular
import app.tandemforactual.ui.generated.resources.paycheck_monthly
import app.tandemforactual.ui.generated.resources.paycheck_semimonthly
import app.tandemforactual.ui.generated.resources.paycheck_weekly

internal fun PayFrequency.label() =
    when (this) {
        PayFrequency.WEEKLY -> Res.string.paycheck_weekly
        PayFrequency.BIWEEKLY -> Res.string.paycheck_biweekly
        PayFrequency.SEMIMONTHLY -> Res.string.paycheck_semimonthly
        PayFrequency.MONTHLY -> Res.string.paycheck_monthly
        PayFrequency.IRREGULAR -> Res.string.paycheck_irregular
        PayFrequency.SCHEDULE -> Res.string.paycheck_from_schedule
    }

internal fun shortDate(iso: String): String =
    formatShortDate(
        CalendarDate(
            iso.take(YEAR_LENGTH).toInt(),
            iso.substring(MONTH_START, MONTH_LENGTH).toInt(),
            iso.substring(DAY_START, DATE_LENGTH).toInt(),
        ),
    )
