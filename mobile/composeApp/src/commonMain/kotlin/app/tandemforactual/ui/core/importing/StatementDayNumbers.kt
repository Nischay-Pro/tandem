package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.DAYS_PER_COMMON_YEAR
import app.tandemforactual.ui.core.DAYS_PER_ERA
import app.tandemforactual.ui.core.LEAP_CENTURY_EVERY
import app.tandemforactual.ui.core.LEAP_YEAR_EVERY
import app.tandemforactual.ui.core.YEARS_PER_CENTURY
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.civilDayNumber
import app.tandemforactual.ui.core.format.parseIsoDate

internal fun isoDayNumber(date: String): Int? {
    val (year, month, day) = parseIsoDate(date) ?: return null
    return (civilDayNumber(year, month, day) - DAYS_FROM_ERA_START_TO_EPOCH).toInt()
}

internal fun isoDate(dayNumber: Int): String {
    val z = dayNumber + DAYS_FROM_ERA_START_TO_EPOCH
    val era = (if (z >= 0) z else z - (DAYS_PER_ERA - 1)) / DAYS_PER_ERA
    val dayOfEra = z - era * DAYS_PER_ERA
    val yearOfEra =
        (dayOfEra - dayOfEra / DAYS_PER_FOUR_YEARS + dayOfEra / DAYS_PER_CENTURY - dayOfEra / (DAYS_PER_ERA - 1)) / DAYS_PER_COMMON_YEAR
    val dayOfYear = dayOfEra - (DAYS_PER_COMMON_YEAR * yearOfEra + yearOfEra / LEAP_YEAR_EVERY - yearOfEra / YEARS_PER_CENTURY)
    val mp = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * mp + 2) / 5 + 1
    val month = if (mp < 10) mp + 3 else mp - 9
    val year = yearOfEra + era * LEAP_CENTURY_EVERY + if (month <= 2) 1 else 0
    return "${year.toString().padStart(YEAR_LENGTH, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

private const val DAYS_FROM_ERA_START_TO_EPOCH = 719_468
private const val DAYS_PER_FOUR_YEARS = LEAP_YEAR_EVERY * DAYS_PER_COMMON_YEAR
private const val DAYS_PER_CENTURY = YEARS_PER_CENTURY * DAYS_PER_COMMON_YEAR + YEARS_PER_CENTURY / LEAP_YEAR_EVERY - 1
