package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_moment_date_at
import app.tandemforactual.ui.generated.resources.sync_moment_today_at
import app.tandemforactual.ui.generated.resources.sync_moment_yesterday_at
import org.jetbrains.compose.resources.stringResource

internal data class MomentFormatTemplates(
    val todayAt: String,
    val yesterdayAt: String,
    val dateAt: String,
) {
    companion object {
        val ENGLISH =
            MomentFormatTemplates(
                todayAt = "today at %1\$s",
                yesterdayAt = "yesterday at %1\$s",
                dateAt = "%1\$s at %2\$s",
            )
    }
}

@Composable
internal fun syncMomentFormatTemplates(): MomentFormatTemplates =
    MomentFormatTemplates(
        todayAt = stringResource(Res.string.sync_moment_today_at),
        yesterdayAt = stringResource(Res.string.sync_moment_yesterday_at),
        dateAt = stringResource(Res.string.sync_moment_date_at),
    )

internal data class CalendarDate(
    val year: Int,
    val month: Int,
    val day: Int,
)

@Composable
internal expect fun platformAppVersionName(): String

/** This app's version as a release (2026.12.5) or nightly (2026.12.03-nightly.412), to compare with the gateway's. */
@Composable
internal expect fun platformBuildVersionName(): String

internal expect fun platformFormatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String

internal expect fun platformFormatReportCurrency(
    minorUnits: Long,
    currencyCode: String?,
    fractionDigits: Int?,
): String

internal expect fun platformFormatDecimal(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String

internal expect fun platformParseDecimalMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings?,
): Long?

internal expect fun platformFormatDate(
    year: Int,
    month: Int,
    day: Int,
    includeYear: Boolean,
): String

internal expect fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String

internal expect fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String

/** A time of day such as 10:00 PM, from minutes after midnight, in the device's own clock style. */
internal expect fun platformFormatTimeOfDay(minuteOfDay: Int): String

/** Minutes after local midnight right now. */
internal expect fun platformMinuteOfDay(): Int

internal expect fun platformMillisUntilNextDay(): Long

internal expect fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String

internal expect fun platformTodayIsoDate(): String

internal expect fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String

internal expect fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String

internal expect fun platformFormatInteger(value: Long): String

internal expect fun platformFormatReportPercentage(ratio: Double): String

internal expect fun platformFormatWholePercentage(value: Long): String

internal expect fun platformCurrencyCode(): String

internal expect fun platformFirstWeekday(): Int

internal expect fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int

internal expect fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

/** The one- or two-letter weekday a calendar column is headed with. */
internal expect fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

internal expect fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

internal fun formatCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatCurrency(minorUnits, displaySettings)

internal fun formatReportCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String =
    platformFormatReportCurrency(
        minorUnits,
        displaySettings?.currencyCode,
        displaySettings?.currencyFractionDigits,
    )

internal fun formatAmount(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String = platformFormatDecimal(minorUnits, displaySettings)

internal fun parseAmountMinorUnits(
    value: String,
    displaySettings: BudgetDisplaySettings? = null,
): Long? = platformParseDecimalMinorUnits(value, displaySettings)

internal fun formatSignedCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings? = null,
): String {
    val formatted = formatCurrency(minorUnits, displaySettings)
    val showsAmount = formatted.any { (it.digitToIntOrNull() ?: 0) != 0 }
    return if (minorUnits > 0 && showsAmount) "+$formatted" else formatted
}

/** Hundredths rounded half away from zero to [visibleDigits] decimals, the way Actual rounds what it shows. */
internal fun roundForDisplay(
    hundredths: Long,
    visibleDigits: Int,
): Long {
    if (visibleDigits >= STORED_AMOUNT_DIGITS) return hundredths
    val step = if (visibleDigits <= 0) 100L else 10L
    val remainder = hundredths % step
    val truncated = hundredths - remainder
    return when {
        remainder * 2 >= step -> truncated + step
        remainder * 2 <= -step -> truncated - step
        else -> truncated
    }
}

internal fun formatDate(date: CalendarDate): String = platformFormatDate(date.year, date.month, date.day, includeYear = true)

internal fun formatDateAtEpochMilliseconds(epochMilliseconds: Long): String = platformFormatDateAtEpochMilliseconds(epochMilliseconds)

internal fun formatMomentAtEpochMilliseconds(
    epochMilliseconds: Long,
    nowEpochMilliseconds: Long,
    templates: MomentFormatTemplates = MomentFormatTemplates.ENGLISH,
): String {
    val day = platformIsoDateAtEpochMilliseconds(epochMilliseconds)
    val today = platformIsoDateAtEpochMilliseconds(nowEpochMilliseconds)
    val time = platformFormatTimeAtEpochMilliseconds(epochMilliseconds)
    return when (day) {
        today -> templates.todayAt.formatMomentTemplate(time)
        previousIsoDate(today) -> templates.yesterdayAt.formatMomentTemplate(time)
        else -> templates.dateAt.formatMomentTemplate(platformFormatDateAtEpochMilliseconds(epochMilliseconds), time)
    }
}

private fun String.formatMomentTemplate(vararg values: String): String =
    values.foldIndexed(this) { index, result, value -> result.replace("%${index + 1}\$s", value) }

internal fun formatShortDate(date: CalendarDate): String = platformFormatDate(date.year, date.month, date.day, includeYear = false)

internal fun formatMonth(
    year: Int,
    month: Int,
): String = platformFormatMonth(year, month, abbreviated = false)

internal fun formatShortMonth(
    year: Int,
    month: Int,
): String = platformFormatMonth(year, month, abbreviated = true)

internal fun formatMonthName(month: Int): String = platformFormatMonthName(month, abbreviated = false)

internal fun formatShortMonthName(month: Int): String = platformFormatMonthName(month, abbreviated = true)

internal fun formatInteger(value: Int): String = platformFormatInteger(value.toLong())

internal fun formatInteger(value: Long): String = platformFormatInteger(value)

internal fun formatReportPercentage(ratio: Double): String = platformFormatReportPercentage(ratio)

internal fun formatWeekday(
    year: Int,
    month: Int,
    day: Int,
): String = platformWeekdayName(year, month, day)

internal fun formatFirstWeekday(): String {
    val firstWeekday = platformFirstWeekday()
    val mayFirstWeekday = platformWeekday(2026, 5, 1)
    val representativeDay = 1 + ((firstWeekday - mayFirstWeekday + 7) % 7)
    return platformFullWeekdayName(2026, 5, representativeDay)
}

/** Formats an amount the way the app does, for surfaces outside Compose such as widgets. */
fun formatBudgetCurrency(
    minorUnits: Long,
    displaySettings: BudgetDisplaySettings?,
): String = platformFormatCurrency(minorUnits, displaySettings)
