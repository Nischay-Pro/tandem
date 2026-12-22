package app.tandemforactual.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.core.net.toUri
import app.tandemforactual.data.store.DueSchedule
import app.tandemforactual.data.store.UpcomingBillsWidgetSummary
import app.tandemforactual.ui.core.format.formatBudgetCurrency
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The bills due soon, one row each with its date and amount, or why there's nothing to show. */
internal fun upcomingBillsWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: UpcomingBillsWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, id, fallbackWidthDp = 250f, fallbackHeightDp = 180f) { upcomingBillsViews(context, summary, it) }

/** The widget at one size: as many bills as fit once their names wrap. */
internal fun upcomingBillsViews(
    context: Context,
    summary: UpcomingBillsWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_bills)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, BILLS_REQUEST))
    val message = billsMessage(summary)
    views.setViewVisibility(R.id.widget_locked, if (message != null) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_rows, if (message == null) View.VISIBLE else View.GONE)
    message?.let { views.setTextViewText(R.id.widget_locked, context.getString(it)) }
    if (message == null && summary != null) {
        val title = context.getString(R.string.widget_bills_label)
        val height = sizeDp.height - WIDGET_ENDS_DP - titleHeightDp(context, title, sizeDp.width) - TITLE_GAP_DP
        val amount = { bill: DueSchedule ->
            bill.amountMinor?.let { formatBudgetCurrency(kotlin.math.abs(it), summary.displaySettings) } ?: ""
        }
        val rows = rowsThatFit(context, summary.bills.take(MAX_BILL_ROWS), sizeDp.width, height) { billLabel(it) to amount(it) }
        val count = context.resources.getQuantityString(R.plurals.widget_summary_bills, summary.bills.size, summary.bills.size)
        val items = summary.bills.map { billLabel(it) to amount(it) }
        views.showRows(context, rows, R.id.widget_rows to R.id.widget_locked, count, items) { row, more ->
            amountRow(context, row.plan, negative = false, more).apply {
                setOnClickPendingIntent(R.id.widget_row, openBill(context, row.item, BILL_ROW_REQUEST_BASE + rows.indexOf(row)))
            }
        }
    }
    return views
}

/** Why the widget lists no bills, or null when it has some to list. */
@StringRes
internal fun billsMessage(summary: UpcomingBillsWidgetSummary?): Int? =
    when {
        summary == null -> R.string.widget_choose_budget
        summary.locked -> R.string.widget_locked
        summary.amountsHidden -> R.string.widget_see_bills
        summary.bills.isEmpty() -> R.string.widget_no_bills
        else -> null
    }

/** "Nov 28 · Rent": when it's due, with day and month in the device's order as in the app, then what it is. */
internal fun billLabel(
    bill: DueSchedule,
    locale: Locale = Locale.getDefault(),
): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "MMMd")
    val date = runCatching { LocalDate.parse(bill.date).format(DateTimeFormatter.ofPattern(pattern, locale)) }.getOrDefault(bill.date)
    return "$date · ${bill.name}"
}

/** Opens Schedules with [bill] ready to post or skip. */
internal fun openBill(
    context: Context,
    bill: DueSchedule,
    requestCode: Int,
): PendingIntent =
    PendingIntent.getActivity(
        context,
        requestCode,
        Intent(Intent.ACTION_VIEW, billLink(bill), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

internal fun billLink(bill: DueSchedule): Uri = "app.tandemforactual://open/bill?id=${Uri.encode(bill.key)}".toUri()

private const val BILLS_REQUEST = 8
private const val BILL_ROW_REQUEST_BASE = 8_000
private const val MAX_BILL_ROWS = 5
