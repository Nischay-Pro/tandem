package app.tandemforactual.android

import android.util.SizeF
import app.tandemforactual.data.store.WidgetCategory

/** Whether a widget this size has no room for its add button, so tapping anywhere on it adds a transaction. */
internal fun isCompactCategoryWidget(sizeDp: SizeF): Boolean {
    val wide = sizeDp.width >= 250f && sizeDp.height >= 110f
    val tall = sizeDp.width >= 180f && sizeDp.height >= 180f
    return !wide && !tall
}

/** How a widget shows its categories: [compact] without the add button, and null [rows] for the first as one large amount. */
internal class CategoryLayout(
    val compact: Boolean,
    val headerDp: Float,
    val rows: List<FittedRow<WidgetCategory>>?,
)

/**
 * Lists the categories that fit beside the add button. The button gives way when only that leaves room for two. A widget
 * too small for the button lists no more than it could beside one, so growing past that size doesn't drop a category. A
 * long name can still wrap more once its amount fits beside it, and leave room for one fewer.
 */
internal fun categoryLayout(
    measure: WidgetTextMeasure,
    title: String,
    categories: List<WidgetCategory>,
    sizeDp: SizeF,
    text: (WidgetCategory) -> Pair<String, String>,
): CategoryLayout {
    fun header(compact: Boolean) = categoryHeaderDp(measure, title, sizeDp.width, compact)

    fun fitting(compact: Boolean) = rowsThatFit(measure, categories, sizeDp.width, sizeDp.height - WIDGET_ENDS_DP - header(compact), text)
    val besideButton = fitting(compact = false).size
    val rows = fitting(compact = true).take(maxOf(LEAST_ROWS, besideButton))
    val single = categories.size == 1
    val compact = isCompactCategoryWidget(sizeDp) || (!single && besideButton < rows.size)
    return CategoryLayout(compact, header(compact), rows.takeUnless { single || (compact && rows.size < LEAST_ROWS) })
}

/** Fewer rows than this look better as one large amount. */
private const val LEAST_ROWS = 2
