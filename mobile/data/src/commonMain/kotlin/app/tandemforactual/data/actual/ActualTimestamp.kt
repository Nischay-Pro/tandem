package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar

/**
 * Actual's hybrid logical clock timestamp: `2015-04-24T22:23:42.123Z-1000-0123456789ABCDEF`. Strings sort in time order,
 * which Actual relies on for last-writer-wins merging.
 */
data class ActualTimestamp(
    val millis: Long,
    val counter: Int,
    val node: String,
) : Comparable<ActualTimestamp> {
    private val text by lazy(LazyThreadSafetyMode.PUBLICATION) {
        "${isoMillis(millis)}-${counter.toString(16).uppercase().padStart(4, '0').takeLast(4)}-${node.padStart(16, '0').takeLast(16)}"
    }

    override fun toString(): String = text

    /** MurmurHash3 of the string form, unsigned, as Actual's `Timestamp.hash()`. */
    fun hash(): Long = murmurHash3(toString())

    override fun compareTo(other: ActualTimestamp): Int = toString().compareTo(other.toString())

    companion object {
        const val MAX_COUNTER = 0xFFFF
        private const val MAX_NODE_LENGTH = 16
        private const val TIMESTAMP_PARTS = 5

        val zero = ActualTimestamp(0, 0, "0000000000000000")

        /** Parses Actual's 46-character form; null when it isn't a valid timestamp. */
        fun parse(value: String): ActualTimestamp? {
            val parts = value.split('-')
            if (parts.size != TIMESTAMP_PARTS) return null
            val millis = parseIsoMillis(parts.subList(0, 3).joinToString("-")) ?: return null
            val counter = parseLeadingHex(parts[3]) ?: return null
            val node = parts[4]
            if (millis < 0 || counter > MAX_COUNTER || node.length > MAX_NODE_LENGTH) return null
            return ActualTimestamp(millis, counter, node)
        }

        /** The lower bound Actual uses when asking a server for messages since an instant. */
        fun since(isoString: String): String = "$isoString-0000-0000000000000000"
    }
}

class ClockDriftException(
    message: String,
) : IllegalStateException(message)

class ClockOverflowException : IllegalStateException("timestamp counter overflow")

/** Generates monotonic timestamps for one device and merges in remote ones, exactly as Actual's send/recv. */
class HybridLogicalClock(
    var timestamp: ActualTimestamp,
    private val maxDriftMillis: Long = DEFAULT_MAX_DRIFT_MILLIS,
) {
    fun send(physicalMillis: Long): ActualTimestamp {
        val lOld = timestamp.millis
        val lNew = maxOf(lOld, physicalMillis)
        val cNew = if (lOld == lNew) timestamp.counter + 1 else 0
        return advance(lNew, cNew, physicalMillis)
    }

    fun receive(
        remote: ActualTimestamp,
        physicalMillis: Long,
    ): ActualTimestamp {
        if (remote.millis - physicalMillis > maxDriftMillis) throw ClockDriftException("maximum clock drift exceeded")
        val lOld = timestamp.millis
        val cOld = timestamp.counter
        val lNew = maxOf(maxOf(lOld, physicalMillis), remote.millis)
        val cNew =
            when {
                lNew == lOld && lNew == remote.millis -> maxOf(cOld, remote.counter) + 1
                lNew == lOld -> cOld + 1
                lNew == remote.millis -> remote.counter + 1
                else -> 0
            }
        return advance(lNew, cNew, physicalMillis)
    }

    private fun advance(
        millis: Long,
        counter: Int,
        physicalMillis: Long,
    ): ActualTimestamp {
        if (millis - physicalMillis > maxDriftMillis) throw ClockDriftException("maximum clock drift exceeded")
        if (counter > ActualTimestamp.MAX_COUNTER) throw ClockOverflowException()
        timestamp = timestamp.copy(millis = millis, counter = counter)
        return timestamp
    }

    companion object {
        const val DEFAULT_MAX_DRIFT_MILLIS = 5 * 60 * 1000L
    }
}

private fun parseLeadingHex(value: String): Int? {
    val digits = value.takeWhile { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
    if (digits.isEmpty()) return null
    return digits.toLongOrNull(HEX_RADIX)?.let { if (it > Int.MAX_VALUE) Int.MAX_VALUE else it.toInt() }
}

private const val HEX_RADIX = 16
private const val MILLIS_PER_DAY = 86_400_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_SECOND = 1000L
private const val MINUTES_PER_HOUR = 60L
private const val SECONDS_PER_MINUTE = 60L
private const val LAST_HOUR = 23L
private const val LAST_MINUTE = 59L
private const val LAST_SECOND = 59L
private const val YEAR_DIGITS = 4
private const val FIELD_DIGITS = 2
private const val MILLIS_DIGITS = 3
private const val FIELDS_PER_DATE_OR_TIME = 3

/** Formats epoch milliseconds like JavaScript's `toISOString()` for years 0–9999. */
internal fun isoMillis(millis: Long): String {
    val days = millis.floorDiv(MILLIS_PER_DAY)
    val ofDay = millis.mod(MILLIS_PER_DAY)
    val (year, month, day) = civilFromDays(days)
    val date = "${pad(year, YEAR_DIGITS)}-${pad(month, FIELD_DIGITS)}-${pad(day, FIELD_DIGITS)}"
    val hours = pad(ofDay / MILLIS_PER_HOUR, FIELD_DIGITS)
    val minutes = pad(ofDay / MILLIS_PER_MINUTE % MINUTES_PER_HOUR, FIELD_DIGITS)
    val seconds = pad(ofDay / MILLIS_PER_SECOND % SECONDS_PER_MINUTE, FIELD_DIGITS)
    return "${date}T$hours:$minutes:$seconds.${pad(ofDay % MILLIS_PER_SECOND, MILLIS_DIGITS)}Z"
}

/** Parses exactly `YYYY-MM-DDTHH:MM:SS.sssZ`, the only form Actual writes into timestamps. */
internal fun parseIsoMillis(value: String): Long? {
    val fields =
        ISO
            .matchEntire(value)
            ?.groupValues
            ?.drop(1)
            ?.map(String::toLong) ?: return null
    val (dateFields, timeFields, millisField) = fields.chunked(FIELDS_PER_DATE_OR_TIME)
    val (year, month, day) = dateFields
    val (hours, minutes, seconds) = timeFields
    val validTime = hours <= LAST_HOUR && minutes <= LAST_MINUTE && seconds <= LAST_SECOND
    return if (validTime && CivilCalendar.isDate(year.toInt(), month.toInt(), day.toInt())) {
        daysFromCivil(year, month, day) * MILLIS_PER_DAY + hours * MILLIS_PER_HOUR + minutes * MILLIS_PER_MINUTE +
            seconds * MILLIS_PER_SECOND + millisField.single()
    } else {
        null
    }
}

private val ISO = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})\.(\d{3})Z""")

private fun pad(
    value: Long,
    width: Int,
): String = value.toString().padStart(width, '0')
