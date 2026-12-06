package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlin.math.abs
import kotlin.math.pow
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitWeekday
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterPercentStyle
import platform.Foundation.NSRecursiveLock
import platform.Foundation.timeIntervalSince1970

private const val APPLE_REFERENCE_DATE_UNIX_SECONDS = 978_307_200.0

@Composable
internal actual fun platformAppVersionName(): String =
    NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "0.1.0"

// Sideloaded nightlies have no store receipt and carry their build date, such as 2026.12.3, as their version.
@Composable
internal actual fun platformBuildVersionName(): String {
    val version = platformAppVersionName()
    val fromStore =
        NSBundle.mainBundle.appStoreReceiptURL
            ?.path
            ?.let { path -> NSFileManager.defaultManager.fileExistsAtPath(path) } == true
    return if (fromStore) version else "$version-nightly"
}

internal actual fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (displaySettings == null) {
        val locale = appFormattingLocale()
        return withNumberFormatter("currency:$locale", {
            NSNumberFormatter().apply {
                this.locale = locale
                numberStyle = NSNumberFormatterCurrencyStyle
            }
        }) { formatter ->
            val shown = roundForDisplay(minorUnits, formatter.maximumFractionDigits.toInt())
            formatter.stringFromNumber(NSNumber(shown.toDouble() / 100.0)) ?: ""
        }
    }
    val fractionDigits = displaySettings.currencyFractionDigits()
    val shown = roundForDisplay(minorUnits, if (displaySettings.hideFraction) 0 else fractionDigits)
    val amount = formatBudgetNumber(abs(shown.toDouble()), displaySettings, fractionDigits)
    val symbol = displaySettings.currencySymbol
    val separator = if (displaySettings.currencySpaceBetweenAmountAndSymbol) "\u202F" else ""
    val formatted =
        if (displaySettings.currencySymbolPosition == "after") {
            "$amount$separator$symbol"
        } else {
            "$symbol$separator$amount"
        }
    return if (shown < 0) "-$formatted" else formatted
}

internal actual fun platformFormatReportCurrency(
    minorUnits: Long,
    currencyCode: String?,
    fractionDigits: Int?,
): String {
    val locale = appFormattingLocale()
    val defaultDigits =
        withNumberFormatter("currency:$locale:$currencyCode", {
            NSNumberFormatter().apply {
                this.locale = locale
                numberStyle = NSNumberFormatterCurrencyStyle
                if (currencyCode != null) this.currencyCode = currencyCode
            }
        }) { it.maximumFractionDigits.toInt() }
    val digits = fractionDigits?.coerceIn(0, 6) ?: defaultDigits
    return withNumberFormatter("currency:$locale:$currencyCode:$digits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
            if (currencyCode != null) this.currencyCode = currencyCode
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }
    }) { formatter ->
        val shown = roundForDisplay(minorUnits, digits)
        formatter.stringFromNumber(NSNumber(shown.toDouble() / 10.0.pow(STORED_AMOUNT_DIGITS.toDouble()))) ?: ""
    }
}

internal actual fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String =
    formatBudgetNumber(minorUnits, displaySettings, typedAmountDigits(displaySettings.currencyFractionDigits()), hideFraction = false)

internal actual fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long? {
    val locale = numberLocale(displaySettings)
    val fractionDigits = typedAmountDigits(displaySettings.currencyFractionDigits())
    val symbols =
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = true
        }
    val decimalSeparator = symbols.decimalSeparator?.firstOrNull() ?: return null
    val groupingSeparator = symbols.groupingSeparator?.firstOrNull() ?: return null
    val secondaryGroupingSize = if (displaySettings?.numberFormat == "comma-dot-in") 2 else 3
    return parseStrictMinorUnits(
        value = value,
        fractionDigits = fractionDigits,
        separators =
            DecimalSeparators(
                decimal = decimalSeparator,
                grouping = groupingSeparator,
                secondaryGroupingSize = secondaryGroupingSize,
            ),
    )?.let { storedHundredths(it, fractionDigits) }
}

private fun formatBudgetNumber(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return formatBudgetNumber(roundForDisplay(minorUnits, visibleDigits).toDouble(), displaySettings, fractionDigits, hideFraction)
}

private fun formatBudgetNumber(
    minorUnits: Double,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    val locale = numberLocale(displaySettings)
    val amount = minorUnits / 10.0.pow(STORED_AMOUNT_DIGITS.toDouble())
    return withNumberFormatter("decimal:$locale:$visibleDigits", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = true
            minimumFractionDigits = visibleDigits.toULong()
            maximumFractionDigits = visibleDigits.toULong()
        }
    }) { it.stringFromNumber(NSNumber(amount)) ?: "" }
}

private fun numberLocale(displaySettings: BudgetDisplaySettings?): NSLocale =
    when (displaySettings?.numberFormat) {
        "comma-dot" -> NSLocale(localeIdentifier = "en_US")
        "dot-comma" -> NSLocale(localeIdentifier = "de_DE")
        "space-comma" -> NSLocale(localeIdentifier = "fr_FR")
        "apostrophe-dot" -> NSLocale(localeIdentifier = "de_CH")
        "comma-dot-in" -> NSLocale(localeIdentifier = "en_IN")
        else -> appFormattingLocale()
    }

internal actual fun platformFormatDate(
    year: Int,
    month: Int,
    day: Int,
    includeYear: Boolean,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("date:$locale:$includeYear", {
        NSDateFormatter().apply {
            this.locale = locale
            dateStyle = if (includeYear) NSDateFormatterMediumStyle else NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

internal actual fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String {
    val locale = appFormattingLocale()
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / 1_000.0 - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return withDateFormatter("date:$locale:medium", {
        NSDateFormatter().apply {
            this.locale = locale
            dateStyle = NSDateFormatterMediumStyle
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String {
    val locale = appFormattingLocale()
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / 1_000.0 - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return withDateFormatter("time:$locale:short", {
        NSDateFormatter().apply {
            this.locale = locale
            timeStyle = NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformFormatTimeOfDay(minuteOfDay: Int): String {
    val components =
        NSDateComponents().apply {
            year = 2001
            month = 1
            day = 1
            hour = (minuteOfDay / 60).toLong()
            minute = (minuteOfDay % 60).toLong()
        }
    val date = IosFormatterCache.withGregorian { it.dateFromComponents(components) } ?: NSDate()
    val locale = appFormattingLocale()
    return withDateFormatter("time:$locale:short", {
        NSDateFormatter().apply {
            this.locale = locale
            timeStyle = NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformMinuteOfDay(): Int {
    val components = NSCalendar.currentCalendar.components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = NSDate())
    return (components.hour * 60 + components.minute).toInt()
}

internal actual fun platformMillisUntilNextDay(): Long {
    val calendar = NSCalendar.currentCalendar
    val now = NSDate()
    val tomorrow = calendar.dateByAddingUnit(NSCalendarUnitDay, value = 1, toDate = now, options = 0u) ?: return MILLIS_PER_HOUR
    val millis = ((calendar.startOfDayForDate(tomorrow).timeIntervalSince1970 - now.timeIntervalSince1970) * 1_000.0).toLong()
    return millis.coerceAtLeast(1_000L)
}

private const val MILLIS_PER_HOUR = 3_600_000L

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String {
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / 1_000.0 - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return formatIsoDate(date)
}

internal actual fun platformTodayIsoDate(): String = formatIsoDate(NSDate())

private fun formatIsoDate(date: NSDate): String {
    val locale = NSLocale(localeIdentifier = "en_US_POSIX")
    return withDateFormatter("date:iso", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = "yyyy-MM-dd"
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = appFormattingLocale()
    val template = if (abbreviated) "yMMM" else "yMMMM"
    return withDateFormatter("month:$locale:$template", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            setLocalizedDateFormatFromTemplate(template)
        }
    }) { it.stringFromDate(calendarDate(year, month, 1)) }
}

internal actual fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = appFormattingLocale()
    val template = if (abbreviated) "LLL" else "LLLL"
    return withDateFormatter("month-name:$locale:$template", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            setLocalizedDateFormatFromTemplate(template)
        }
    }) { it.stringFromDate(calendarDate(2000, month, 1)) }
}

internal actual fun platformFormatInteger(value: Long): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("integer:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            maximumFractionDigits = 0uL
        }
    }) { it.stringFromNumber(NSNumber(longLong = value)) ?: value.toString() }
}

internal actual fun platformFormatReportPercentage(ratio: Double): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("percent:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterPercentStyle
            minimumFractionDigits = 0uL
            maximumFractionDigits = 1uL
        }
    }) { it.stringFromNumber(NSNumber(ratio.coerceAtLeast(0.0))) ?: "0%" }
}

internal actual fun platformFormatWholePercentage(value: Long): String {
    val locale = appFormattingLocale()
    return withNumberFormatter("whole-percent:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterPercentStyle
            minimumFractionDigits = 0uL
            maximumFractionDigits = 0uL
        }
    }) {
        it.stringFromNumber(NSNumber(value.toDouble() / 100.0))
            ?: platformFormatReportPercentage(value.toDouble() / 100.0)
    }
}

internal actual fun platformCurrencyCode(): String = appFormattingLocale().objectForKey(NSLocaleCurrencyCode) as String

private fun BudgetDisplaySettings?.currencyFractionDigits(): Int {
    if (this != null) return this.currencyFractionDigits
    val locale = appFormattingLocale()
    return withNumberFormatter("currency:$locale", {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
        }
    }) { it.maximumFractionDigits.toInt() }
}

internal actual fun platformFirstWeekday(): Int = NSCalendar.currentCalendar.firstWeekday.toInt()

internal actual fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int = NSCalendar.currentCalendar.component(NSCalendarUnitWeekday, fromDate = calendarDate(year, month, day)).toInt()

internal actual fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = platformWeekdayName(year, month, day)

internal actual fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("weekday:$locale", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = "EEEEE"
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("weekday-full:$locale", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = "EEEE"
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

private object IosFormatterCache {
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
        while (cache.size > 64) cache.remove(cache.keys.first())
    }
}

private fun <T> withNumberFormatter(
    key: String,
    create: () -> NSNumberFormatter,
    use: (NSNumberFormatter) -> T,
): T = IosFormatterCache.withNumber(key, create, use)

private fun <T> withDateFormatter(
    key: String,
    create: () -> NSDateFormatter,
    use: (NSDateFormatter) -> T,
): T =
    IosFormatterCache.withDate(key, create) { formatter ->
        formatter.timeZone = NSCalendar.currentCalendar.timeZone
        use(formatter)
    }

private fun calendarDate(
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
private fun gregorianCalendar(): NSCalendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
