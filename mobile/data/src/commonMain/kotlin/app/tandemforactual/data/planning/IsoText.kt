package app.tandemforactual.data.planning

/** The parts of `yyyy`, `yyyy-MM` and `yyyy-MM-dd` text. */
internal object IsoText {
    const val YEAR_LENGTH = 4
    const val MONTH_LENGTH = 7
    const val DATE_LENGTH = 10

    /** The `yyyy-MM` month that [text] starts with. */
    fun month(text: String): String = text.take(MONTH_LENGTH)

    /** The `yyyy-MM-dd` date that [text] starts with. */
    fun date(text: String): String = text.take(DATE_LENGTH)

    fun year(text: String): Int = text.take(YEAR_LENGTH).toInt()

    /** The month of the year, 1 to 12, in `yyyy-MM` text. */
    fun monthNumber(text: String): Int = text.substring(YEAR_LENGTH + 1, MONTH_LENGTH).toInt()

    /** The day of the month in `yyyy-MM-dd` text. */
    fun dayOfMonth(date: String): Int = date.drop(MONTH_LENGTH + 1).toInt()
}
