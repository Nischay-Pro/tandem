package app.tandemforactual.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.CategoryWidgetSummary
import app.tandemforactual.data.store.WidgetCategory
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** The most categories each widget size lists, by the smallest size in dp each needs. */
internal enum class CategoryWidgetSize(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val rows: Int,
) {
    COMPACT(minWidthDp = 110f, minHeightDp = 110f, rows = 4),
    SHORT(minWidthDp = 250f, minHeightDp = 110f, rows = 2),
    TALL(minWidthDp = 180f, minHeightDp = 180f, rows = 4),
    TALLER(minWidthDp = 180f, minHeightDp = 250f, rows = 6),
    ;

    companion object {
        fun of(
            widthDp: Float,
            heightDp: Float,
        ): CategoryWidgetSize = entries.lastOrNull { widthDp >= it.minWidthDp && heightDp >= it.minHeightDp } ?: COMPACT
    }
}

internal fun categoryWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: CategoryWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, id, fallbackWidthDp = 180f, fallbackHeightDp = 180f) { categoryViews(context, id, summary, it) }

internal fun categoryViews(
    context: Context,
    id: Int,
    summary: CategoryWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val size = CategoryWidgetSize.of(sizeDp.width, sizeDp.height)
    val views = RemoteViews(context.packageName, R.layout.widget_category)
    val compact = size == CategoryWidgetSize.COMPACT
    views.setOnClickPendingIntent(R.id.widget_add, openApp(context, ACTION_ADD_TRANSACTION, ADD_REQUEST))
    views.setViewVisibility(R.id.widget_add, if (compact) View.GONE else View.VISIBLE)
    val categories = summary?.categories.orEmpty()
    val needsSetup = summary != null && !summary.amountsHidden && categories.isEmpty()
    val message = categoryMessage(summary, needsSetup)
    views.setOnClickPendingIntent(android.R.id.background, categoryTap(context, id, needsSetup, compact && message == null))
    views.setViewVisibility(R.id.widget_locked, if (message != null) View.VISIBLE else View.GONE)
    message?.let { views.setTextViewText(R.id.widget_locked, context.getString(it)) }
    views.setViewVisibility(R.id.widget_single, View.GONE)
    views.setViewVisibility(R.id.widget_rows, View.GONE)
    if (message == null) showCategories(context, views, categories, summary?.displaySettings, size, sizeDp)
    return views
}

private fun categoryTap(
    context: Context,
    id: Int,
    needsSetup: Boolean,
    addsTransaction: Boolean,
): PendingIntent =
    when {
        needsSetup -> widgetSetup(context, id)
        addsTransaction -> openApp(context, ACTION_ADD_TRANSACTION, ADD_REQUEST)
        else -> openApp(context, null, 0)
    }

private fun categoryMessage(
    summary: CategoryWidgetSummary?,
    needsSetup: Boolean,
): Int? =
    when {
        summary == null -> R.string.widget_choose_budget
        summary.locked -> R.string.widget_locked
        summary.amountsHidden -> R.string.widget_see_budget
        needsSetup -> R.string.widget_choose_categories
        else -> null
    }

private fun showCategories(
    context: Context,
    views: RemoteViews,
    categories: List<WidgetCategory>,
    settings: BudgetDisplaySettings?,
    size: CategoryWidgetSize,
    sizeDp: SizeF,
) {
    val measure = PaintMeasure(context)
    val compact = size == CategoryWidgetSize.COMPACT
    val header = categoryHeaderDp(measure, context.getString(R.string.widget_category_title), sizeDp.width, compact)
    val items = categories.map { it.name to rowAmount(context, it, settings) }
    val height = sizeDp.height - WIDGET_ENDS_DP - header
    val rows = categoryRows(measure, categories, size, sizeDp.width, height) { it.name to rowAmount(context, it, settings) }
    if (rows == null) {
        views.setViewVisibility(R.id.widget_single, View.VISIBLE)
        val more = moreSpoken(items.drop(1)) { moreLead(context, it) }
        showSingle(context, views, categories.first(), more, settings, sizeDp.width, height)
    } else {
        val count = context.resources.getQuantityString(R.plurals.widget_summary_categories, categories.size, categories.size)
        views.showRows(context, rows, R.id.widget_rows to R.id.widget_locked, count, items) { row, more ->
            amountRow(context, row.plan, row.item.balanceMinor < 0, more)
        }
    }
}

/** The categories a widget lists in [roomDp] under its title, or null when it shows the first as one large amount instead. */
internal fun categoryRows(
    measure: WidgetTextMeasure,
    categories: List<WidgetCategory>,
    size: CategoryWidgetSize,
    widthDp: Float,
    roomDp: Float,
    text: (WidgetCategory) -> Pair<String, String>,
): List<FittedRow<WidgetCategory>>? {
    val rows = rowsThatFit(measure, categories.take(size.rows), widthDp, roomDp, text)
    val single = categories.size == 1 || (size == CategoryWidgetSize.COMPACT && rows.size < 2)
    return rows.takeUnless { single }
}

/**
 * One category as a large amount under the title, with its name below when there is room. TalkBack reads the name in
 * full even when it is shortened or left out, then [more], the categories after it that the widget has no room for.
 */
private fun showSingle(
    context: Context,
    views: RemoteViews,
    category: WidgetCategory,
    more: String?,
    settings: BudgetDisplaySettings?,
    widthDp: Float,
    roomDp: Float,
) {
    val overspent = category.balanceMinor < 0
    val full = if (overspent) context.getString(R.string.widget_category_overspent, category.name) else category.name
    val captions = if (overspent) listOf(full, category.name) else listOf(full)
    val plan = planSingle(PaintMeasure(context), formatBudgetCurrency(category.balanceMinor, settings), captions, widthDp, roomDp)
    val shown = if (overspent) R.id.widget_single_amount_negative else R.id.widget_single_amount
    views.showAmount(shown, if (overspent) R.id.widget_single_amount else R.id.widget_single_amount_negative, plan.amount)
    views.setContentDescription(shown, spokenWith(plan.amount.spoken, listOfNotNull(full.takeIf { plan.caption == null }, more)))
    views.setTextViewText(R.id.widget_single_caption, plan.caption.orEmpty())
    views.setContentDescription(R.id.widget_single_caption, full)
    views.setViewVisibility(R.id.widget_single_caption, if (plan.caption != null) View.VISIBLE else View.GONE)
}

/** A single category's amount and the caption under it, if any, [heightDp] tall together. */
internal class SinglePlan(
    val amount: FittedAmount,
    val caption: String?,
    val heightDp: Float,
)

/**
 * Lays out one category in [roomDp] under the title: the first of [captions] that fits beside the amount, else no
 * caption, and the amount shrinks further when even it alone is too tall, so the title always stays.
 */
internal fun planSingle(
    measure: WidgetTextMeasure,
    amount: String,
    captions: List<String>,
    widthDp: Float,
    roomDp: Float,
): SinglePlan {
    val textWidth = widthDp - WIDGET_SIDES_DP
    var fitted = fitAmount(measure, amount, SINGLE_AMOUNT_SP, textWidth)
    captions.forEach { caption ->
        val height = fitted.heightDp + measure.heightDp(caption, CAPTION_SP, bold = false, widthDp = textWidth)
        if (height <= roomDp) return SinglePlan(fitted, caption, height)
    }
    var sp = SINGLE_AMOUNT_SP
    while (fitted.heightDp > roomDp && sp > SMALLEST_SINGLE_SP) {
        sp -= 1f
        fitted = fitAmount(measure, amount, sp, textWidth)
    }
    return SinglePlan(fitted, null, fitted.heightDp)
}

/** The header's height: the add button's, or the title's once it wraps beside the button, or alone when [compact]. */
internal fun categoryHeaderDp(
    measure: WidgetTextMeasure,
    title: String,
    widthDp: Float,
    compact: Boolean,
): Float {
    val button = if (compact) 0f else ADD_BUTTON_DP
    return maxOf(button, measure.heightDp(title, TITLE_SP, bold = true, widthDp = widthDp - WIDGET_SIDES_DP - button))
}

private fun rowAmount(
    context: Context,
    category: WidgetCategory,
    settings: BudgetDisplaySettings?,
): String {
    val balance = formatBudgetCurrency(kotlin.math.abs(category.balanceMinor), settings)
    return if (category.balanceMinor < 0) context.getString(R.string.widget_category_over, balance) else balance
}

/** Opens this widget's settings so someone can pick its categories again. */
internal fun widgetSetup(
    context: Context,
    id: Int,
): PendingIntent =
    PendingIntent.getActivity(
        context,
        WIDGET_SETUP_REQUEST_BASE + id,
        Intent(context, WidgetSetupActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

private const val WIDGET_SETUP_REQUEST_BASE = 10_000
internal const val ADD_BUTTON_DP = 40f
private const val ADD_REQUEST = 1
private const val SINGLE_AMOUNT_SP = 24f
private const val CAPTION_SP = 12f
private const val SMALLEST_SINGLE_SP = 10f
