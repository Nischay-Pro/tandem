package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/** The sizes, in dp, widgets lay out for on Android 12+; the launcher shows the largest that fits, so text never measures too wide. */
internal val listWidgetSizes: List<SizeF> =
    listOf(110f, 180f, 250f, 320f).flatMap { width -> listOf(110f, 180f, 250f, 340f).map { height -> SizeF(width, height) } }

/** A widget's views for each of [listWidgetSizes], or for the size the launcher reports before Android 12. */
internal fun sizedWidgetViews(
    manager: AppWidgetManager,
    id: Int,
    fallback: SizeF,
    build: (SizeF) -> RemoteViews,
): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return RemoteViews(listWidgetSizes.associateWith(build))
    val options = manager.getAppWidgetOptions(id)
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    return build(if (width == 0 || height == 0) fallback else SizeF(width.toFloat(), height.toFloat()))
}

/** Measures widget text in dp; tests swap in a fixed-width stand-in for the device's fonts. */
internal interface WidgetTextMeasure {
    fun widthDp(
        text: String,
        sp: Float,
        bold: Boolean,
    ): Float

    fun heightDp(
        text: String,
        sp: Float,
        bold: Boolean,
        widthDp: Float,
    ): Float
}

/** Measures text with the device's fonts and font scale, as widget TextViews draw it. */
internal class PaintMeasure(
    private val context: Context,
) : WidgetTextMeasure {
    override fun widthDp(
        text: String,
        sp: Float,
        bold: Boolean,
    ): Float = lineWidthDp(context, text, sp, bold)

    override fun heightDp(
        text: String,
        sp: Float,
        bold: Boolean,
        widthDp: Float,
    ): Float = wrappedHeightDp(context, text, sp, bold, widthDp)
}

/** The height, in dp, [text] takes at [sp] once it wraps to [widthDp], as a widget TextView draws it. */
internal fun wrappedHeightDp(
    context: Context,
    text: String,
    sp: Float,
    bold: Boolean,
    widthDp: Float,
): Float {
    val density = context.resources.displayMetrics.density
    val width = ((widthDp - WRAP_SLACK_DP) * density).toInt().coerceAtLeast(1)
    val builder = StaticLayout.Builder.obtain(text, 0, text.length, widgetPaint(context, sp, bold), width)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
    return builder.build().height / density
}

/** The height, in dp, of a widget's [title] once it wraps to the widget's width. */
internal fun titleHeightDp(
    context: Context,
    title: String,
    widthDp: Float,
): Float = wrappedHeightDp(context, title, TITLE_SP, bold = true, widthDp = widthDp - WIDGET_SIDES_DP)

/** The width, in dp, [text] takes on one line at [sp]. */
internal fun lineWidthDp(
    context: Context,
    text: String,
    sp: Float,
    bold: Boolean,
): Float = widgetPaint(context, sp, bold).measureText(text) / context.resources.displayMetrics.density

/** A row that fits, with the [plan] it lays out by. */
internal class FittedRow<T>(
    val item: T,
    val plan: RowPlan,
)

/**
 * The first rows that fit in [heightDp], each planned for a widget [widthDp] wide: a long name or amount leaves rows out
 * instead of being cut. Empty when not even the first row fits, so the widget can show a summary instead.
 */
internal fun <T> rowsThatFit(
    measure: WidgetTextMeasure,
    items: List<T>,
    widthDp: Float,
    heightDp: Float,
    text: (T) -> Pair<String, String>,
): List<FittedRow<T>> {
    var used = 0f
    return items
        .map { item -> text(item).let { (name, amount) -> FittedRow(item, planRow(measure, name, amount, widthDp)) } }
        .takeWhile { row ->
            used += row.plan.heightDp
            used <= heightDp
        }
}

internal fun <T> rowsThatFit(
    context: Context,
    items: List<T>,
    widthDp: Float,
    heightDp: Float,
    text: (T) -> Pair<String, String>,
): List<FittedRow<T>> = rowsThatFit(PaintMeasure(context), items, widthDp, heightDp, text)

/**
 * Shows the fitted rows in [rowsId], or [summary] in [messageId] when not even one row fits. [items] is every row's
 * name and amount, so TalkBack hears the rows left out too.
 */
internal fun <T> RemoteViews.showRows(
    context: Context,
    rows: List<FittedRow<T>>,
    ids: Pair<Int, Int>,
    summary: String,
    items: List<Pair<String, String>>,
    row: (FittedRow<T>, String?) -> RemoteViews,
) {
    val (rowsId, messageId) = ids
    addRows(context, rows, rowsId, items, row)
    setViewVisibility(rowsId, if (rows.isEmpty()) View.GONE else View.VISIBLE)
    setViewVisibility(messageId, if (rows.isEmpty()) View.VISIBLE else View.GONE)
    if (rows.isEmpty()) {
        setTextViewText(messageId, summary)
        setContentDescription(messageId, rowsSpoken(summary, items))
    }
}

/** Adds [rows] to [rowsId]; the last one also reads out the [items] past them, as "and 2 more: …". */
internal fun <T> RemoteViews.addRows(
    context: Context,
    rows: List<FittedRow<T>>,
    rowsId: Int,
    items: List<Pair<String, String>>,
    row: (FittedRow<T>, String?) -> RemoteViews,
) {
    removeAllViews(rowsId)
    val more = moreSpoken(items.drop(rows.size)) { moreLead(context, it) }
    rows.forEachIndexed { index, fitted -> addView(rowsId, row(fitted, more.takeIf { index == rows.lastIndex })) }
}

/** "and 2 more: Phone, $45.00; Coffee, $18.50" for [hidden] rows, led by [lead] of their count, or null when every row shows. */
internal fun moreSpoken(
    hidden: List<Pair<String, String>>,
    lead: (Int) -> String,
): String? = hidden.takeIf { it.isNotEmpty() }?.let { rowsSpoken(lead(it.size), it) }

/** "and 2 more", for [count] rows a widget had no room to show. */
internal fun moreLead(
    context: Context,
    count: Int,
): String = context.resources.getQuantityString(R.plurals.widget_spoken_more, count, count)

/** What TalkBack reads for a count [summary] that stands in for [rows]: the count, then every row's name and amount. */
internal fun rowsSpoken(
    summary: String,
    rows: List<Pair<String, String>>,
): String = "$summary: " + rows.joinToString("; ") { (name, amount) -> spokenWith(name, listOf(amount)) }

private fun widgetPaint(
    context: Context,
    sp: Float,
    bold: Boolean,
): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

/** Wraps a little narrower than the TextView, so a line that only just fits on screen counts as wrapping. */
internal const val WRAP_SLACK_DP = 4f

/** The text size of every widget title. */
internal const val TITLE_SP = 13f

/** The side padding of the list widgets' layouts. */
internal const val WIDGET_SIDES_DP = 18f + 12f

/** The gap under the title of widget_bills and widget_spending. */
internal const val TITLE_GAP_DP = 6f

/** The top and bottom padding of the list widgets' layouts. */
internal const val WIDGET_ENDS_DP = 28f
