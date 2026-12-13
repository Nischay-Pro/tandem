package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.format.IsoCalendar.DAYS_PER_ERA
import app.tandemforactual.ui.core.format.IsoCalendar.YEAR_LENGTH
import app.tandemforactual.ui.core.format.parseIsoDate

internal fun isoDayNumber(date: String): Int? {
    val (year, month, day) = parseIsoDate(date) ?: return null
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yearOfEra = y - era * 400
    val dayOfYear = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * DAYS_PER_ERA + dayOfEra - DAYS_FROM_ERA_START_TO_EPOCH
}

internal fun isoDate(dayNumber: Int): String {
    val z = dayNumber + DAYS_FROM_ERA_START_TO_EPOCH
    val era = (if (z >= 0) z else z - 146_096) / DAYS_PER_ERA
    val dayOfEra = z - era * DAYS_PER_ERA
    val yearOfEra = (dayOfEra - dayOfEra / 1_460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val mp = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * mp + 2) / 5 + 1
    val month = if (mp < 10) mp + 3 else mp - 9
    val year = yearOfEra + era * 400 + if (month <= 2) 1 else 0
    return "${year.toString().padStart(YEAR_LENGTH, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

private const val DAYS_FROM_ERA_START_TO_EPOCH = 719_468
