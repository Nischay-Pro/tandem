package app.tandemforactual.data.regions.au.pension

import app.tandemforactual.data.planning.FORTNIGHTS_PER_YEAR
import app.tandemforactual.data.planning.MONTHS_PER_YEAR

/** The Age Pension's maximum rate a fortnight with the Pension and Energy Supplements, before the means tests, from the date it applies. */
data class AgePensionRate(
    val from: String,
    val singleMinor: Long,
    val coupleEachMinor: Long,
)

/** Australia's Age Pension, from 67 for anyone born from 1957, means-tested on income and assets. */
object AuAgePension {
    const val ID = "au-age-pension"

    val rates: List<AgePensionRate> = listOf(AgePensionRate("2026-09-20", 123_770, 93_300))

    /** The latest rate in force on [isoDate], or the earliest known before that. */
    fun rateOn(isoDate: String): AgePensionRate = rates.lastOrNull { it.from <= isoDate } ?: rates.first()

    /** A fortnightly amount as a monthly one: 26 fortnights over 12 months. */
    fun monthly(fortnightlyMinor: Long): Long = fortnightlyMinor * FORTNIGHTS_PER_YEAR / MONTHS_PER_YEAR
}
