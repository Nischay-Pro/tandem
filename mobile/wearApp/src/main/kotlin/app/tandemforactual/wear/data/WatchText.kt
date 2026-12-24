package app.tandemforactual.wear.data

import android.content.res.Resources
import android.text.format.DateFormat
import app.tandemforactual.watch.HIDDEN_AMOUNT
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.format
import app.tandemforactual.watch.money
import app.tandemforactual.wear.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

/** The words the watch shows, kept apart from layout so tiles, complications and screens say the same thing. */
object WatchText {
    fun deliveryTitle(
        res: Resources,
        delivery: QuickAddDelivery,
    ): String =
        when (delivery) {
            QuickAddDelivery.SENT -> res.getString(R.string.watch_delivery_sent)
            QuickAddDelivery.SAVED, QuickAddDelivery.HELD -> res.getString(R.string.watch_delivery_saved)
            QuickAddDelivery.FULL -> res.getString(R.string.watch_delivery_full)
            QuickAddDelivery.UNLINKED -> res.getString(R.string.watch_delivery_unlinked)
            QuickAddDelivery.NOT_READY -> res.getString(R.string.watch_delivery_not_ready)
        }

    fun deliveryDetail(
        res: Resources,
        delivery: QuickAddDelivery,
    ): String? =
        when (delivery) {
            QuickAddDelivery.SENT -> null
            QuickAddDelivery.SAVED -> res.getString(R.string.watch_delivery_saved_detail)
            QuickAddDelivery.HELD -> res.getString(R.string.watch_delivery_held_detail)
            QuickAddDelivery.FULL -> res.getString(R.string.watch_delivery_full_detail)
            QuickAddDelivery.UNLINKED -> res.getString(R.string.watch_delivery_unlinked_detail)
            QuickAddDelivery.NOT_READY -> res.getString(R.string.watch_delivery_not_ready_detail)
        }

    /** "$93.62 a day · 9 days left", or "$93.62 for today" on the month's last day; null while amounts can't be shown. */
    fun perDay(
        res: Resources,
        summary: WatchSummary,
    ): String? {
        val minor = summary.perDayMinor?.takeIf { summary.amountsShown }
        val days = summary.daysLeft
        if (minor == null || days == null) return null
        val amount = summary.money(minor)
        return if (days == 1) {
            res.getString(R.string.watch_per_day_today, amount)
        } else {
            res.getQuantityString(R.plurals.watch_per_day, days, amount, days)
        }
    }

    /** The glance's large figure, its label and the other figure in small type, led by an amount a day unless the phone says otherwise. */
    fun headline(
        res: Resources,
        summary: WatchSummary,
    ): Headline {
        val perDay = summary.perDayMinor?.takeIf { summary.amountsShown && summary.perDayFirst }
        val days = summary.daysLeft
        if (perDay != null && days != null) {
            val label =
                if (days == 1) {
                    res.getString(R.string.watch_left_for_today)
                } else {
                    res.getQuantityString(R.plurals.watch_a_day_days_left, days, days)
                }
            val short = res.getString(if (days == 1) R.string.watch_today else R.string.watch_a_day)
            val month = res.getString(R.string.watch_left_this_month, summary.money(summary.leftToSpendMinor))
            return Headline(perDay, label, month, short)
        }
        val leftToSpend = res.getString(R.string.tile_left_to_spend)
        return Headline(summary.leftToSpendMinor, leftToSpend, perDay(res, summary), leftToSpend, perDayFirst = false)
    }

    /** "Synced 10:42", or null before the phone has synced. */
    fun synced(
        res: Resources,
        summary: WatchSummary,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String? {
        val at = summary.syncedAtEpochMs ?: return null
        return res.getString(R.string.watch_synced, shortTime(at, zone, locale))
    }

    /** "€20 left" or "€20 over", or the hidden mark when amounts can't be shown. */
    fun categoryStatus(
        res: Resources,
        summary: WatchSummary,
        category: WatchCategory,
    ): String {
        val left = category.leftMinor
        if (!summary.amountsShown || left == null) return HIDDEN_AMOUNT
        val amount = summary.money.format(abs(left))
        return res.getString(if (left < 0) R.string.watch_category_over else R.string.watch_category_left, amount)
    }

    fun billDate(
        isoDate: String,
        locale: Locale = Locale.getDefault(),
        weekday: Boolean = true,
    ): String {
        val formatter = dayFormatter(if (weekday) "EEEMMMd" else DAY_AND_MONTH, locale)
        return runCatching { formatter.format(LocalDate.parse(isoDate)) }
            .getOrDefault(isoDate)
    }

    /** A bill's amount as money going out, without a minus sign. */
    fun billAmount(
        summary: WatchSummary,
        minor: Long?,
    ): String = summary.money(minor?.let(::abs))

    /** A bill's amount as the phone words it: a range as "a to b", a rough one with "About", and hidden when amounts are. */
    fun billAmountText(
        res: Resources,
        summary: WatchSummary,
        bill: WatchBill,
    ): String {
        val low = bill.amountMinor
        val high = bill.amountHighMinor
        return when {
            !summary.amountsShown || low == null -> billAmount(summary, low)
            high != null -> res.getString(R.string.watch_amount_range, billAmount(summary, low), billAmount(summary, high))
            bill.approximate -> res.getString(R.string.watch_amount_about, billAmount(summary, low))
            else -> billAmount(summary, low)
        }
    }

    /** A bill's date, named "Overdue" or "Due today" as the phone names them when it has come. */
    fun billDue(
        res: Resources,
        isoDate: String,
        today: LocalDate = LocalDate.now(),
        weekday: Boolean = true,
    ): String {
        val due = runCatching { LocalDate.parse(isoDate) }.getOrNull()
        return when {
            due == null -> billDate(isoDate, weekday = weekday)
            due.isBefore(today) -> res.getString(R.string.watch_bill_overdue, billDate(isoDate, weekday = weekday))
            due == today -> res.getString(R.string.watch_bill_due_today)
            else -> billDate(isoDate, weekday = weekday)
        }
    }

    fun shortAmount(
        summary: WatchSummary,
        minor: Long?,
    ): String {
        if (!summary.amountsShown || minor == null) return HIDDEN_AMOUNT
        val units = abs(minor) / 100
        val sign = if (minor < 0) "−" else ""
        val symbol =
            summary.money.symbol
                .takeIf { it.length <= 2 }
                .orEmpty()
        val number =
            when {
                units >= 1_000_000 -> "${units / 1_000_000}M"
                units >= 10_000 -> "${units / 1_000}k"
                else -> units.toString()
            }
        return if (summary.money.symbolAfter) "$sign$number$symbol" else "$sign$symbol$number"
    }
}

/** [short] titles the tile and complications, where the full [label] doesn't fit; [perDayFirst] when it leads with an amount a day. */
data class Headline(
    val minor: Long?,
    val label: String,
    val secondary: String?,
    val short: String,
    val perDayFirst: Boolean = true,
)

private const val DAY_AND_MONTH = "MMMd"

/** The fields in [skeleton] in the order [locale] writes them, as the phone shows dates. */
private fun dayFormatter(
    skeleton: String,
    locale: Locale,
): DateTimeFormatter = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

/** The time alone for today, otherwise the day and month. */
internal fun shortTime(
    epochMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(zone)
    val pattern =
        if (time.toLocalDate() == LocalDate.now(zone)) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        } else {
            dayFormatter(DAY_AND_MONTH, locale)
        }
    return pattern.withLocale(locale).format(time)
}
