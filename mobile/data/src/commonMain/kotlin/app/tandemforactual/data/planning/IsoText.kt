package app.tandemforactual.data.planning

internal object IsoText {
    const val YEAR_LENGTH = 4
    const val MONTH_LENGTH = 7
    const val DATE_LENGTH = 10

    fun month(text: String): String = text.take(MONTH_LENGTH)

    fun date(text: String): String = text.take(DATE_LENGTH)

    fun year(text: String): Int = text.take(YEAR_LENGTH).toInt()

    fun monthNumber(text: String): Int = text.substring(YEAR_LENGTH + 1, MONTH_LENGTH).toInt()

    fun dayOfMonth(date: String): Int = date.drop(MONTH_LENGTH + 1).toInt()
}
