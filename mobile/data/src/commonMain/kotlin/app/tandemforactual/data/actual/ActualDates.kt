package app.tandemforactual.data.actual

/** Calendar arithmetic on Actual's `yyyy-MM-dd` dates and `yyyyMMdd` integers, using days since 1970-01-01. */
object ActualDates {
    private const val YEAR_DIGITS = 4
    private const val MONTH_END = 6
    private const val FIELD_DIGITS = 2
    private const val DATE_INT_YEAR = 10_000L
    private const val DATE_INT_MONTH = 100L

    fun toInt(isoDate: String): Long = isoDate.replace("-", "").toLong()

    fun fromInt(date: Long): String =
        date.toString().let { "${it.take(YEAR_DIGITS)}-${it.substring(YEAR_DIGITS, MONTH_END)}-${it.takeLast(FIELD_DIGITS)}" }

    fun dayNumber(date: Long): Long = daysFromCivil(date / DATE_INT_YEAR, date / DATE_INT_MONTH % DATE_INT_MONTH, date % DATE_INT_MONTH)

    fun addDays(
        isoDate: String,
        days: Int,
    ): String {
        val (y, m, d) = isoDate.split('-').map(String::toLong)
        val (year, month, day) = civilFromDays(daysFromCivil(y, m, d) + days)
        return "${pad(year, YEAR_DIGITS)}-${pad(month, FIELD_DIGITS)}-${pad(day, FIELD_DIGITS)}"
    }

    private fun pad(
        value: Long,
        width: Int,
    ): String = value.toString().padStart(width, '0')
}
