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
import androidx.core.os.BundleCompat

/** The sizes, in dp, widgets lay out for on Android 12+; the launcher shows the largest that fits, so text never measures too wide. */
internal val listWidgetSizes: List<SizeF> =
    listOf(110f, 180f, 250f, 320f).flatMap { width -> listOf(110f, 180f, 250f, 340f).map { height -> SizeF(width, height) } }

/** The [reported] sizes the launcher shows the widget at, measured exactly, then as many of [listWidgetSizes] as Android takes. */
internal fun widgetLayoutSizes(reported: List<SizeF>): List<SizeF> =
    (reported.filter { it.width > 0 && it.height > 0 } + listWidgetSizes).distinct().take(MAX_WIDGET_SIZES)

/** A widget's views for each of [widgetLayoutSizes], or for the size the launcher reports before Android 12. */
internal fun sizedWidgetViews(
    manager: AppWidgetManager,
    id: Int,
    fallbackWidthDp: Float,
    fallbackHeightDp: Float,
    build: (SizeF) -> RemoteViews,
): RemoteViews {
    val options = manager.getAppWidgetOptions(id)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val reported = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        return RemoteViews(widgetLayoutSizes(reported.orEmpty()).associateWith(build))
    }
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    return build(if (width == 0 || height == 0) SizeF(fallbackWidthDp, fallbackHeightDp) else SizeF(width.toFloat(), height.toFloat()))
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

/** The room under [title] in widget_bills. */
internal fun titledRoom(
    context: Context,
    title: String,
    sizeDp: SizeF,
): MessageRoom =
    MessageRoom(
        title,
        listOf(R.id.widget_budget_name),
        headerDp = titleHeightDp(context, title, sizeDp.width) + TITLE_GAP_DP,
        widthDp = sizeDp.width - WIDGET_SIDES_DP,
        heightDp = sizeDp.height - WIDGET_ENDS_DP,
    )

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

/** Shows the fitted rows, or [summary] in [room] when not even one fits; TalkBack also hears the [items] left out. */
internal fun <T> RemoteViews.showRows(
    context: Context,
    rows: List<FittedRow<T>>,
    room: MessageRoom,
    summary: String,
    items: List<Pair<String, String>>,
    row: (FittedRow<T>, String?) -> RemoteViews,
) {
    addRows(context, rows, R.id.widget_rows, items, row)
    setViewVisibility(R.id.widget_rows, if (rows.isEmpty()) View.GONE else View.VISIBLE)
    if (rows.isEmpty()) showMessage(context, summary, room, rowsSpoken(summary, items))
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

private fun widgetPaint(
    context: Context,
    sp: Float,
    bold: Boolean,
): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

/** The most sizes one RemoteViews takes. */
private const val MAX_WIDGET_SIZES = 16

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
