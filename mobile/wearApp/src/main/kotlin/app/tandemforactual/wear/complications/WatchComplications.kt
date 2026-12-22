package app.tandemforactual.wear.complications

import android.app.PendingIntent
import android.content.res.Resources
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import app.tandemforactual.watch.HIDDEN_AMOUNT
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.R
import app.tandemforactual.wear.data.WatchText
import kotlin.math.abs

/** Complication data built only from the summary on the watch, so it shows the same privacy state as the app. */
object WatchComplications {
    /**
     * Left to spend in [categoryId], or the whole budget without one; a ranged value falls back to the first category,
     * and shows an empty range while amounts are hidden or locked. Every answer is of the requested [type] or no data,
     * as a watch face refuses any other.
     */
    fun leftToSpend(
        res: Resources,
        summary: WatchSummary?,
        categoryId: String?,
        type: ComplicationType,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null) return NoDataComplicationData()
        val chosen = summary.categories.firstOrNull { it.id == categoryId }
        return when (type) {
            ComplicationType.SHORT_TEXT -> {
                val left = left(res, summary, chosen)
                ShortTextComplicationData
                    .Builder(plain(left.text), left.description)
                    .setTitle(plain(left.title))
                    .setTapAction(tap)
                    .build()
            }

            ComplicationType.RANGED_VALUE -> {
                ranged(res, summary, chosen ?: summary.categories.firstOrNull(), tap)
            }

            else -> {
                NoDataComplicationData()
            }
        }
    }

    /** What's left to budget; it comes only as short text. */
    fun toBudget(
        res: Resources,
        summary: WatchSummary?,
        type: ComplicationType,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null || type != ComplicationType.SHORT_TEXT) return NoDataComplicationData()
        val text = shown(res, summary, summary.toBudgetMinor)
        return ShortTextComplicationData
            .Builder(plain(text), described(res, res.getString(R.string.complication_to_budget), summary, text))
            .setTitle(plain(res.getString(R.string.watch_budget)))
            .setTapAction(tap)
            .build()
    }

    /**
     * The next bill: its amount titled with its name, or name, amount and date where there's room. Without a bill, or
     * while locked, long text says so in full.
     */
    fun nextBill(
        res: Resources,
        summary: WatchSummary?,
        type: ComplicationType,
        tap: PendingIntent?,
    ): ComplicationData {
        if (summary == null || type !in TEXT_TYPES) return NoDataComplicationData()
        val locked = summary.state == WatchState.LOCKED
        val bill = summary.bills.firstOrNull().takeUnless { locked }
        val amount =
            when {
                locked -> shown(res, summary, null)
                bill == null -> res.getString(R.string.watch_none)
                else -> shown(res, summary, bill.amountMinor?.let(::abs))
            }
        val described =
            if (bill == null) {
                res.getString(R.string.watch_next_bill_amount, amount)
            } else {
                res.getString(R.string.watch_next_bill_named, bill.name, WatchText.billDate(bill.date))
            }
        return if (type == ComplicationType.LONG_TEXT) {
            val line = bill?.let { "${it.name} · ${WatchText.billAmount(summary, it.amountMinor)} · ${WatchText.billDate(it.date)}" }
            LongTextComplicationData
                .Builder(plain(line ?: described), plain(described))
                .setTapAction(tap)
                .build()
        } else {
            ShortTextComplicationData
                .Builder(plain(amount), plain(described))
                .setTitle(plain(bill?.name ?: res.getString(R.string.watch_bills)))
                .setTapAction(tap)
                .build()
        }
    }

    private fun ranged(
        res: Resources,
        summary: WatchSummary,
        category: WatchCategory?,
        tap: PendingIntent?,
    ): ComplicationData {
        if (category == null && summary.amountsShown) return NoDataComplicationData()
        val left = left(res, summary, category)
        val budgeted = (category?.budgetedMinor ?: 0).coerceAtLeast(1).toFloat()
        val value = if (summary.amountsShown) (left.minor ?: 0).coerceIn(0, budgeted.toLong()).toFloat() else 0f
        return RangedValueComplicationData
            .Builder(value, 0f, budgeted, left.description)
            .setText(plain(left.text))
            .setTitle(plain(left.title))
            .setTapAction(tap)
            .build()
    }

    private fun left(
        res: Resources,
        summary: WatchSummary,
        category: WatchCategory?,
    ): Left {
        val headline = WatchText.headline(res, summary)
        val minor = if (category == null) headline.minor else category.leftMinor
        val text = shown(res, summary, minor)
        val title = category?.name ?: if (headline.perDayFirst) headline.short else res.getString(R.string.watch_left)
        return Left(minor, text, title, described(res, category?.name ?: headline.label, summary, text))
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

    private val TEXT_TYPES = setOf(ComplicationType.SHORT_TEXT, ComplicationType.LONG_TEXT)
}

private class Left(
    val minor: Long?,
    val text: String,
    val title: String,
    val description: ComplicationText,
)
