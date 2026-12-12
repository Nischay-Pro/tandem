package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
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

/** The height, in dp, [text] takes at [sp] once it wraps to [widthDp], as a widget TextView draws it. */
internal fun wrappedHeightDp(
    context: Context,
    text: String,
    sp: Float,
    bold: Boolean,
    widthDp: Float,
): Float {
    val density = context.resources.displayMetrics.density
    val width = (widthDp * density).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, widgetPaint(context, sp, bold), width).build()
    return layout.height / density
}

/** The height, in dp, of a widget's [title] once it wraps to the widget's width. */
internal fun titleHeightDp(
    context: Context,
    title: String,
    widthDp: Float,
): Float = wrappedHeightDp(context, title, TITLE_SP, bold = true, widthDp = widthDp - WIDGET_SIDES_DP)

/** The width, in dp, [text] takes on one line at [sp]. */
private fun lineWidthDp(
    context: Context,
    text: String,
    sp: Float,
    bold: Boolean,
): Float = widgetPaint(context, sp, bold).measureText(text) / context.resources.displayMetrics.density

/**
 * The first rows that fit in [heightDp] once each name wraps beside its amount: a long name leaves rows out instead of
 * being cut. At least [minimum] rows stay, so a list widget whose first name alone is too tall still shows it.
 */
internal fun <T> rowsThatFit(
    context: Context,
    items: List<T>,
    widthDp: Float,
    heightDp: Float,
    minimum: Int,
    text: (T) -> Pair<String, String>,
): List<T> {
    var used = 0f
    val fitting =
        items.takeWhile { item ->
            val (name, amount) = text(item)
            val nameWidth = widthDp - ROW_SIDES_DP - lineWidthDp(context, amount, ROW_SP, bold = true)
            used += wrappedHeightDp(context, name, ROW_SP, bold = false, widthDp = nameWidth) + ROW_PADDING_DP
            used <= heightDp
        }
    return if (fitting.size >= minimum) fitting else items.take(minimum)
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

/** The widget's side padding, the row's end padding and the gap before the amount, from widget_category_row. */
private const val ROW_SIDES_DP = 18f + 12f + 6f + 12f
private const val ROW_PADDING_DP = 6f
private const val ROW_SP = 14f

/** The text size of every widget title. */
internal const val TITLE_SP = 13f

/** The side padding of the list widgets' layouts. */
internal const val WIDGET_SIDES_DP = 18f + 12f

/** The gap under the title of widget_bills and widget_spending. */
internal const val TITLE_GAP_DP = 6f

/** The top and bottom padding of the list widgets' layouts. */
internal const val WIDGET_ENDS_DP = 28f
