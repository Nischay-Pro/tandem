package app.tandemforactual.ui.core.format

import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat as AndroidDateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.tandemforactual.data.store.BudgetDisplaySettings
import java.math.BigDecimal
import java.text.DateFormat
import java.text.DecimalFormatSymbols
import java.text.Format
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

private data class BudgetNumberFormatKey(
    val locale: Locale,
    val fractionDigits: Int,
)

private val budgetNumberFormats =
    object : ThreadLocal<MutableMap<BudgetNumberFormatKey, NumberFormat>>() {
        override fun initialValue(): MutableMap<BudgetNumberFormatKey, NumberFormat> = mutableMapOf()
    }

private data class FormatKey(
    val kind: String,
    val locale: Locale,
    val zone: String? = null,
    val detail: String? = null,
    val digits: Int = 0,
)

private val cachedFormats =
    object : ThreadLocal<MutableMap<FormatKey, Format>>() {
        override fun initialValue(): MutableMap<FormatKey, Format> = mutableMapOf()
    }

@Suppress("UNCHECKED_CAST")
private fun <T : Format> cachedFormat(
    key: FormatKey,
    create: () -> T,
): T = requireNotNull(cachedFormats.get()).getOrPut(key, create) as T

private fun defaultZone(): String = TimeZone.getDefault().id

@Composable
@Suppress("DEPRECATION")
internal actual fun platformAppVersionName(): String {
    val context = LocalContext.current
    val packageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
    return packageInfo.versionName ?: "0.1.0"
}

@Composable
internal actual fun platformBuildVersionName(): String = platformAppVersionName()

internal actual fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (displaySettings == null) {
        val locale = Locale.getDefault()
        val currency = runCatching { Currency.getInstance(locale) }.getOrNull()
        val fractionDigits = currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
        return currencyFormat(locale, currency, fractionDigits)
            .format(BigDecimal.valueOf(roundForDisplay(minorUnits, fractionDigits)).movePointLeft(STORED_AMOUNT_DIGITS))
    }

    val fractionDigits = displaySettings.currencyFractionDigits
    val shown = roundForDisplay(minorUnits, if (displaySettings.hideFraction) 0 else fractionDigits)
    val amount = formatBudgetNumber(BigDecimal.valueOf(shown).abs(), displaySettings, fractionDigits)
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
    val locale = Locale.getDefault()
    val currency = currencyCode?.let { runCatching { Currency.getInstance(it) }.getOrNull() }
    val digits = fractionDigits ?: currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
    return currencyFormat(locale, currency, digits)
        .format(BigDecimal.valueOf(roundForDisplay(minorUnits, digits)).movePointLeft(STORED_AMOUNT_DIGITS))
}

private fun currencyFormat(
    locale: Locale,
    currency: Currency?,
    digits: Int,
): NumberFormat =
    cachedFormat(FormatKey("currency", locale, detail = currency?.currencyCode, digits = digits)) {
        NumberFormat.getCurrencyInstance(locale).apply {
            if (currency != null) this.currency = currency
            minimumFractionDigits = digits
            maximumFractionDigits = digits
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
    val symbols = DecimalFormatSymbols.getInstance(locale)
    val secondaryGroupingSize = if (displaySettings?.numberFormat == "comma-dot-in") 2 else 3
    val digits = typedAmountDigits(displaySettings.currencyFractionDigits())
    return parseStrictMinorUnits(
        value = value,
        fractionDigits = digits,
        separators =
            DecimalSeparators(
                decimal = symbols.decimalSeparator,
                grouping = symbols.groupingSeparator,
                secondaryGroupingSize = secondaryGroupingSize,
            ),
    )?.let { storedHundredths(it, digits) }
}

private fun formatBudgetNumber(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return formatBudgetNumber(BigDecimal.valueOf(roundForDisplay(minorUnits, visibleDigits)), displaySettings, fractionDigits, hideFraction)
}

private fun formatBudgetNumber(
    minorUnits: BigDecimal,
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
    hideFraction: Boolean = displaySettings?.hideFraction == true,
): String {
    val visibleDigits = if (hideFraction) 0 else fractionDigits
    return budgetNumberFormat(displaySettings, visibleDigits)
        .format(minorUnits.movePointLeft(STORED_AMOUNT_DIGITS))
}

private fun budgetNumberFormat(
    displaySettings: BudgetDisplaySettings?,
    fractionDigits: Int,
): NumberFormat {
    val locale = numberLocale(displaySettings)
    val key = BudgetNumberFormatKey(locale, fractionDigits)
    val cache = requireNotNull(budgetNumberFormats.get())
    return cache.getOrPut(key) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }
}

private fun numberLocale(displaySettings: BudgetDisplaySettings?): Locale =
    when (displaySettings?.numberFormat) {
        "comma-dot" -> Locale.US
        "dot-comma" -> Locale.GERMANY
        "space-comma" -> Locale.FRANCE
        "apostrophe-dot" -> Locale.forLanguageTag("de-CH")
        "comma-dot-in" -> Locale.forLanguageTag("en-IN")
        else -> Locale.getDefault()
    }

private fun BudgetDisplaySettings?.currencyFractionDigits(): Int {
    if (this != null) return this.currencyFractionDigits
    val currency =
        runCatching { Currency.getInstance(Locale.getDefault()) }.getOrNull()
    return currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
}

internal actual fun platformFormatDate(
    year: Int,
    month: Int,
    day: Int,
    includeYear: Boolean,
): String = dateFormat(if (includeYear) DateFormat.MEDIUM else DateFormat.SHORT).format(calendarDate(year, month, day))

internal actual fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    dateFormat(DateFormat.MEDIUM).format(Date(epochMilliseconds))

internal actual fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String =
    shortTimeFormat().format(Date(epochMilliseconds))

private fun dateFormat(style: Int): DateFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("date", locale, defaultZone(), digits = style)) { DateFormat.getDateInstance(style, locale) }
}

private fun shortTimeFormat(): DateFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("time", locale, defaultZone())) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
}

private fun patternFormat(
    pattern: String,
    locale: Locale,
    gregorian: Boolean = false,
): SimpleDateFormat =
    cachedFormat(FormatKey("pattern", locale, defaultZone(), pattern, if (gregorian) 1 else 0)) {
        SimpleDateFormat(pattern, locale).apply { if (gregorian) calendar = GregorianCalendar(locale) }
    }

internal actual fun platformFormatTimeOfDay(minuteOfDay: Int): String =
    shortTimeFormat().format(
        Calendar
            .getInstance()
            .apply {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
            }.time,
    )

internal actual fun platformMinuteOfDay(): Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

internal actual fun platformMillisUntilNextDay(): Long = millisUntilNextLocalMidnight(System.currentTimeMillis(), TimeZone.getDefault())

internal fun millisUntilNextLocalMidnight(
    nowMillis: Long,
    zone: TimeZone,
): Long {
    val next =
        Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    return (next.timeInMillis - nowMillis).coerceAtLeast(1_000L)
}

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    patternFormat("yyyy-MM-dd", Locale.US).format(Date(epochMilliseconds))

internal actual fun platformTodayIsoDate(): String = platformIsoDateAtEpochMilliseconds(System.currentTimeMillis())

internal actual fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = Locale.getDefault()
    val format =
        cachedFormat(FormatKey("month", locale, defaultZone(), digits = if (abbreviated) 1 else 0)) {
            val template = if (abbreviated) "MMMy" else "MMMMy"
            val pattern =
                runCatching { AndroidDateFormat.getBestDateTimePattern(locale, template) }.getOrNull()
                    ?: fallbackMonthYearPattern(locale, abbreviated)
            SimpleDateFormat(pattern, locale).apply { calendar = GregorianCalendar(locale) }
        }
    return format.format(calendarDate(year, month, 1))
}

internal actual fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String {
    val pattern = if (abbreviated) "LLL" else "LLLL"
    return patternFormat(pattern, Locale.getDefault(), gregorian = true).format(calendarDate(2000, month, 1))
}

private sealed interface DatePatternPart {
    val pattern: String
}

private data class DatePatternField(
    val symbol: Char,
    val count: Int,
) : DatePatternPart {
    override val pattern: String = symbol.toString().repeat(count)
}

private data class DatePatternLiteral(
    override val pattern: String,
) : DatePatternPart

/**
 * Android's best-pattern API is unavailable in plain JVM host tests. Derive the host fallback from
 * the locale's long date pattern, retaining the locale's month/year order and any month/year unit
 * markers rather than assuming English ordering or spacing.
 */
private fun fallbackMonthYearPattern(
    locale: Locale,
    abbreviated: Boolean,
): String {
    val datePattern =
        (DateFormat.getDateInstance(DateFormat.LONG, locale) as? SimpleDateFormat)?.toPattern()
            ?: return if (abbreviated) "MMM y" else "MMMM y"
    val parts = parseDatePattern(datePattern)
    val monthIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "ML" }
    val yearIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "yYuUr" }
    if (monthIndex < 0 || yearIndex < 0) return if (abbreviated) "MMM y" else "MMMM y"

    val dayIndex = parts.indexOfFirst { it is DatePatternField && it.symbol in "dDFg" }
    val firstIndex = minOf(monthIndex, yearIndex)
    val lastIndex = maxOf(monthIndex, yearIndex)
    val hasDayBetweenMonthAndYear = dayIndex in (firstIndex + 1) until lastIndex
    val monthField = parts[monthIndex] as DatePatternField
    val monthSuffix =
        parts
            .drop(monthIndex + 1)
            .takeWhile { it is DatePatternLiteral }
            .joinToString("") { it.pattern }
    val hasMonthUnit = monthSuffix.any(Char::isLetter)
    val formattedMonth =
        if (monthField.count <= 2 && hasMonthUnit) {
            monthField.pattern
        } else {
            monthField.symbol.toString().repeat(if (abbreviated) 3 else 4)
        }
    val fields = parts.mapIndexed { index, part -> if (index == monthIndex) formattedMonth else part.pattern }

    val monthYearPattern =
        if (hasDayBetweenMonthAndYear) {
            val laterIndex = maxOf(monthIndex, yearIndex)
            val dayConnector =
                (if (dayIndex < laterIndex) parts.subList(dayIndex + 1, laterIndex) else parts.subList(laterIndex + 1, dayIndex))
                    .filterIsInstance<DatePatternLiteral>()
                    .joinToString("") { it.pattern }
            val connector = if (dayConnector.any(Char::isLetter)) dayConnector else " "
            fields[firstIndex] + connector + fields[lastIndex]
        } else {
            fields.subList(firstIndex, lastIndex + 1).joinToString("")
        }

    val suffix =
        if (dayIndex > lastIndex || dayIndex < firstIndex || dayIndex < 0) {
            parts
                .drop(lastIndex + 1)
                .takeWhile { it is DatePatternLiteral }
                .joinToString("") { it.pattern }
                .takeIf { literal -> dayIndex <= lastIndex || literal.any(Char::isLetter) }
                .orEmpty()
        } else {
            ""
        }
    return monthYearPattern + suffix
}

private fun parseDatePattern(pattern: String): List<DatePatternPart> {
    val parts = mutableListOf<DatePatternPart>()
    val literal = StringBuilder()
    var quoted = false
    var index = 0
    while (index < pattern.length) {
        val char = pattern[index]
        if (char == '\'') {
            literal.append(char)
            if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                literal.append(pattern[index + 1])
                index += 2
                continue
            }
            quoted = !quoted
            index++
            continue
        }
        if (!quoted && char.isLetter()) {
            if (literal.isNotEmpty()) {
                parts += DatePatternLiteral(literal.toString())
                literal.clear()
            }
            var end = index + 1
            while (end < pattern.length && pattern[end] == char) end++
            parts += DatePatternField(char, end - index)
            index = end
        } else {
            literal.append(char)
            index++
        }
    }
    if (literal.isNotEmpty()) parts += DatePatternLiteral(literal.toString())
    return parts
}

internal actual fun platformFormatInteger(value: Long): String {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("integer", locale)) { NumberFormat.getIntegerInstance(locale) }.format(value)
}

internal actual fun platformFormatReportPercentage(ratio: Double): String = percentFormat(1).format(ratio.coerceAtLeast(0.0))

internal actual fun platformFormatWholePercentage(value: Long): String = percentFormat(0).format(value.toDouble() / 100.0)

private fun percentFormat(maximumFractionDigits: Int): NumberFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("percent", locale, digits = maximumFractionDigits)) {
        NumberFormat.getPercentInstance(locale).apply {
            minimumFractionDigits = 0
            this.maximumFractionDigits = maximumFractionDigits
        }
    }
}

internal actual fun platformCurrencyCode(): String =
    runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("XXX")

internal actual fun platformFirstWeekday(): Int = Calendar.getInstance(Locale.getDefault()).firstDayOfWeek

internal actual fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int = Calendar.getInstance(Locale.getDefault()).apply { time = calendarDate(year, month, day) }.get(Calendar.DAY_OF_WEEK)

internal actual fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat("EEEEE", Locale.getDefault()).format(calendarDate(year, month, day))

internal actual fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String =
    android.icu.text
        .SimpleDateFormat("EEEEE", Locale.getDefault())
        .format(calendarDate(year, month, day))

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat("EEEE", Locale.getDefault()).format(calendarDate(year, month, day))

private fun calendarDate(
    year: Int,
    month: Int,
    day: Int,
): Date =
    GregorianCalendar(Locale.getDefault())
        .apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }.time
