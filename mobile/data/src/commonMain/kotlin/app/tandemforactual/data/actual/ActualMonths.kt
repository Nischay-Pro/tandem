package app.tandemforactual.data.actual

/** Calendar months as Actual writes them: `YYYY-MM`. */
internal object ActualMonths {
    private const val MONTHS_PER_YEAR = 12
    private const val YEAR_DIGITS = 4
    private const val FIELD_DIGITS = 2
    private const val MONTH_START = 5
    private const val MONTH_TEXT_LENGTH = 7
    private const val DATE_INT_YEAR = 10_000L
    private const val DATE_INT_MONTH = 100L
    private const val LAST_POSSIBLE_DAY = 31

    fun of(
        year: Int,
        month: Int,
    ): String = "${year.toString().padStart(YEAR_DIGITS, '0')}-${month.toString().padStart(FIELD_DIGITS, '0')}"

    fun fromDateInt(date: Long): String = of((date / DATE_INT_YEAR).toInt(), (date / DATE_INT_MONTH % DATE_INT_MONTH).toInt())

    fun fromIsoDate(date: String): String = date.substring(0, MONTH_TEXT_LENGTH)

    fun add(
        month: String,
        count: Int,
    ): String {
        val year = month.substring(0, YEAR_DIGITS).toInt()
        val index = year * MONTHS_PER_YEAR + month.substring(MONTH_START, MONTH_TEXT_LENGTH).toInt() - 1 + count
        return of(index.floorDiv(MONTHS_PER_YEAR), index.mod(MONTHS_PER_YEAR) + 1)
    }

    fun rangeInclusive(
        start: String,
        end: String,
    ): List<String> = generateSequence(start) { add(it, 1) }.takeWhile { it <= end }.toList()

    fun dbMonth(month: String): Long = month.replace("-", "").toLong()

    fun firstDay(month: String): Long = dbMonth(month) * DATE_INT_MONTH + 1

    fun lastDay(month: String): Long = dbMonth(month) * DATE_INT_MONTH + LAST_POSSIBLE_DAY

    fun dateString(date: Long): String {
        val year = (date / DATE_INT_YEAR).toString().padStart(YEAR_DIGITS, '0')
        val month = (date / DATE_INT_MONTH % DATE_INT_MONTH).toString().padStart(FIELD_DIGITS, '0')
        return "$year-$month-${(date % DATE_INT_MONTH).toString().padStart(FIELD_DIGITS, '0')}"
    }

    fun dateInt(isoDate: String): Long = isoDate.replace("-", "").toLong()
}
