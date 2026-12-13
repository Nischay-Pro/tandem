package app.tandemforactual.wear.complications

import android.app.PendingIntent
import android.content.res.Resources
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import app.tandemforactual.watch.HIDDEN_AMOUNT
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.R
import app.tandemforactual.wear.data.WatchText
import kotlin.math.abs

/** Complication data built only from the summary on the watch, so it shows the same privacy state as the app. */
object WatchComplications {
    /** Left to spend in [categoryId], or the whole budget without one; a ranged value falls back to the first category. */
    fun leftToSpend(
        res: Resources,
        summary: WatchSummary?,
        categoryId: String?,
        type: ComplicationType,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null) return NoDataComplicationData()
        val category =
            summary.categories.firstOrNull { it.id == categoryId }
                ?: summary.categories.firstOrNull().takeIf { type == ComplicationType.RANGED_VALUE }
        val headline = WatchText.headline(res, summary)
        val left = category?.leftMinor ?: headline.minor.takeIf { category == null }
        val text = shown(res, summary, left)
        val title = category?.name ?: if (headline.perDayFirst) headline.short else res.getString(R.string.watch_left)
        val description = described(res, category?.name ?: headline.label, summary, text)
        return if (type == ComplicationType.RANGED_VALUE && category != null) {
            val budgeted = (category.budgetedMinor ?: 0).coerceAtLeast(1).toFloat()
            val value = if (summary.amountsShown) (left ?: 0).coerceIn(0, budgeted.toLong()).toFloat() else 0f
            RangedValueComplicationData
                .Builder(value, 0f, budgeted, description)
                .setText(plain(text))
                .setTitle(plain(title))
                .setTapAction(tap)
                .build()
        } else {
            ShortTextComplicationData
                .Builder(plain(text), description)
                .setTitle(plain(title))
                .setTapAction(tap)
                .build()
        }
    }

    fun toBudget(
        res: Resources,
        summary: WatchSummary?,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null) return NoDataComplicationData()
        val text = shown(res, summary, summary.toBudgetMinor)
        return ShortTextComplicationData
            .Builder(plain(text), described(res, res.getString(R.string.complication_to_budget), summary, text))
            .setTitle(plain(res.getString(R.string.watch_budget)))
            .setTapAction(tap)
            .build()
    }

    /** The next bill: its amount titled with its name, or name, amount and date where there's room. */
    fun nextBill(
        res: Resources,
        summary: WatchSummary?,
        type: ComplicationType,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null) return NoDataComplicationData()
        val locked = summary.state == WatchState.LOCKED
        val bill = summary.bills.firstOrNull().takeUnless { locked }
        val name = bill?.name ?: res.getString(R.string.watch_bills)
        val amount =
            when {
                locked -> shown(res, summary, null)
                bill == null -> res.getString(R.string.watch_none)
                else -> shown(res, summary, bill.amountMinor?.let(::abs))
            }
        val description =
            if (bill == null) {
                plain(res.getString(R.string.watch_next_bill_amount, amount))
            } else {
                plain(res.getString(R.string.watch_next_bill_named, bill.name, WatchText.billDate(bill.date)))
            }
        return if (type == ComplicationType.LONG_TEXT && bill != null) {
            val line = "${bill.name} · ${WatchText.billAmount(summary, bill.amountMinor)} · ${WatchText.billDate(bill.date)}"
            LongTextComplicationData
                .Builder(plain(line), description)
                .setTapAction(tap)
                .build()
        } else {
            ShortTextComplicationData
                .Builder(plain(amount), description)
                .setTitle(plain(name))
                .setTapAction(tap)
                .build()
        }
    }

    private fun shown(
        res: Resources,
        summary: WatchSummary,
        minor: Long?,
    ): String =
        when (summary.state) {
            WatchState.LOCKED -> res.getString(R.string.watch_locked)
            WatchState.AMOUNTS_HIDDEN -> HIDDEN_AMOUNT
            WatchState.VISIBLE -> WatchText.shortAmount(summary, minor)
        }

    private fun described(
        res: Resources,
        label: String,
        summary: WatchSummary,
        text: String,
    ) = plain(res.getString(R.string.watch_labelled, label, if (summary.amountsShown) text else res.getString(R.string.watch_hidden)))

    private fun plain(text: String) = PlainComplicationText.Builder(text).build()
}
