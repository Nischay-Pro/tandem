package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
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
