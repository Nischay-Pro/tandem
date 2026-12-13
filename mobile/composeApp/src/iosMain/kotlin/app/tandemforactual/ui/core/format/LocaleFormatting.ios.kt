package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSRecursiveLock

internal const val APPLE_REFERENCE_DATE_UNIX_SECONDS = 978_307_200.0
private const val MAX_CACHED_FORMATTERS = 64

/** The full version, such as 2026.12.5-nightly.412; CFBundleShortVersionString holds only its three numbers. */
internal fun iosVersionName(): String =
    NSBundle.mainBundle.objectForInfoDictionaryKey("TandemVersion") as? String
        ?: NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
        ?: ""

@Composable
internal actual fun platformAppVersionName(): String = iosVersionName()

internal object IosFormatterCache {
    private val lock = NSRecursiveLock()
    private val numbers = linkedMapOf<String, NSNumberFormatter>()
    private val dates = linkedMapOf<String, NSDateFormatter>()
    private var gregorian: NSCalendar? = null

    fun <T> withGregorian(use: (NSCalendar) -> T): T {
        lock.lock()
        try {
            val calendar = gregorian ?: gregorianCalendar().also { gregorian = it }
            calendar.timeZone = NSCalendar.currentCalendar.timeZone
            return use(calendar)
        } finally {
            lock.unlock()
        }
    }

    fun <T> withNumber(
        key: String,
        create: () -> NSNumberFormatter,
        use: (NSNumberFormatter) -> T,
    ): T {
        lock.lock()
        try {
            val formatter = numbers.remove(key) ?: create()
            numbers[key] = formatter
            trim(numbers)
            return use(formatter)
        } finally {
            lock.unlock()
        }
    }

    fun <T> withDate(
        key: String,
        create: () -> NSDateFormatter,
        use: (NSDateFormatter) -> T,
    ): T {
        lock.lock()
        try {
            val formatter = dates.remove(key) ?: create()
            dates[key] = formatter
            trim(dates)
            return use(formatter)
        } finally {
            lock.unlock()
        }
    }

    private fun <T> trim(cache: LinkedHashMap<String, T>) {
        while (cache.size > MAX_CACHED_FORMATTERS) cache.remove(cache.keys.first())
    }
}

internal fun <T> withNumberFormatter(
    key: String,
    create: () -> NSNumberFormatter,
    use: (NSNumberFormatter) -> T,
): T = IosFormatterCache.withNumber(key, create, use)

internal fun <T> withDateFormatter(
    key: String,
    create: () -> NSDateFormatter,
    use: (NSDateFormatter) -> T,
): T =
    IosFormatterCache.withDate(key, create) { formatter ->
        formatter.timeZone = NSCalendar.currentCalendar.timeZone
        use(formatter)
    }

internal fun calendarDate(
    year: Int,
    month: Int,
    day: Int,
): NSDate {
    val components =
        NSDateComponents().apply {
            this.year = year.toLong()
            this.month = month.toLong()
            this.day = day.toLong()
            hour = 12
        }
    return IosFormatterCache.withGregorian { it.dateFromComponents(components) } ?: NSDate()
}

/** Dates are stored and computed in the Gregorian calendar whatever calendar the phone shows. */
internal fun gregorianCalendar(): NSCalendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
