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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

private data class BudgetNumberFormatKey(
    val locale: Locale,
    val fractionDigits: Int,
)

private val budgetNumberFormats =
    object : ThreadLocal<MutableMap<BudgetNumberFormatKey, NumberFormat>>() {
        override fun initialValue(): MutableMap<BudgetNumberFormatKey, NumberFormat> = mutableMapOf()
    }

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

internal actual fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (displaySettings == null) {
        val locale = Locale.getDefault()
        val currency = runCatching { Currency.getInstance(locale) }.getOrNull()
        val fractionDigits = currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
        return NumberFormat
            .getCurrencyInstance(locale)
            .apply {
                if (currency != null) this.currency = currency
                minimumFractionDigits = fractionDigits
                maximumFractionDigits = fractionDigits
            }.format(BigDecimal.valueOf(roundForDisplay(minorUnits, fractionDigits)).movePointLeft(STORED_AMOUNT_DIGITS))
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
    return NumberFormat
        .getCurrencyInstance(locale)
        .apply {
            if (currency != null) this.currency = currency
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(BigDecimal.valueOf(roundForDisplay(minorUnits, digits)).movePointLeft(STORED_AMOUNT_DIGITS))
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
): String =
    DateFormat
        .getDateInstance(
            if (includeYear) DateFormat.MEDIUM else DateFormat.SHORT,
            Locale.getDefault(),
        ).format(calendarDate(year, month, day))

internal actual fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(Date(epochMilliseconds))

internal actual fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(epochMilliseconds))

internal actual fun platformFormatTimeOfDay(minuteOfDay: Int): String =
    DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(
        Calendar
            .getInstance()
            .apply {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
            }.time,
    )

internal actual fun platformMinuteOfDay(): Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMilliseconds))

internal actual fun platformTodayIsoDate(): String = platformIsoDateAtEpochMilliseconds(System.currentTimeMillis())

internal actual fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String {
    val locale = Locale.getDefault()
    val template = if (abbreviated) "MMMy" else "MMMMy"
    val pattern =
        try {
            AndroidDateFormat.getBestDateTimePattern(locale, template)
        } catch (_: RuntimeException) {
            // Android's host-test stubs do not implement this API.
            when (locale.language) {
                "ja", "zh" -> "yyyy年M月"
                "ko" -> "yyyy년 M월"
                else -> if (abbreviated) "MMM yyyy" else "MMMM yyyy"
            }
        }
    return SimpleDateFormat(pattern, locale)
        .format(calendarDate(year, month, 1))
}

internal actual fun platformFormatInteger(value: Int): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)

internal actual fun platformFormatReportPercentage(ratio: Double): String =
    NumberFormat
        .getPercentInstance(Locale.getDefault())
        .apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 1
        }.format(ratio.coerceAtLeast(0.0))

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
): String = SimpleDateFormat("EEEEE", Locale.getDefault()).format(calendarDate(year, month, day))

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = SimpleDateFormat("EEEE", Locale.getDefault()).format(calendarDate(year, month, day))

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
