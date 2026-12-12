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

/** The most categories each widget size lists, by the smallest size in dp each needs; one row shows as a single large amount. */
internal enum class CategoryWidgetSize(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val rows: Int,
) {
    COMPACT(110f, 110f, 1),
    SHORT(250f, 110f, 2),
    TALL(180f, 180f, 4),
    TALLER(180f, 250f, 6),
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
): RemoteViews = sizedWidgetViews(manager, id, SizeF(180f, 180f)) { categoryViews(context, id, summary, it) }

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
    val message =
        when {
            summary == null -> R.string.widget_choose_budget
            summary.locked -> R.string.widget_locked
            summary.amountsHidden -> R.string.widget_see_budget
            needsSetup -> R.string.widget_choose_categories
            else -> null
        }
    val tap =
        when {
            needsSetup -> widgetSetup(context, id)
            compact && message == null -> openApp(context, ACTION_ADD_TRANSACTION, ADD_REQUEST)
            else -> openApp(context, null, 0)
        }
    views.setOnClickPendingIntent(android.R.id.background, tap)
    views.setViewVisibility(R.id.widget_locked, if (message != null) View.VISIBLE else View.GONE)
    message?.let { views.setTextViewText(R.id.widget_locked, context.getString(it)) }
    val single = message == null && (size.rows == 1 || categories.size == 1)
    views.setViewVisibility(R.id.widget_single, if (single) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_rows, if (message == null && !single) View.VISIBLE else View.GONE)
    val settings = summary?.displaySettings
    val header = categoryHeaderDp(context, sizeDp.width, compact)
    if (single) {
        showSingle(context, views, categories.first(), settings, sizeDp, header)
    } else if (message == null) {
        val height = sizeDp.height - WIDGET_ENDS_DP - header
        val rows = rowsThatFit(context, categories.take(size.rows), sizeDp.width, height) { it.name to rowAmount(context, it, settings) }
        val count = context.resources.getQuantityString(R.plurals.widget_summary_categories, categories.size, categories.size)
        views.showRows(rows, R.id.widget_rows, R.id.widget_locked, count) { amountRow(context, it.plan, it.item.balanceMinor < 0) }
    }
    return views
}

/**
 * One category as a large amount over its name. When they don't all fit, the title steps aside first, then the
 * "overspent" note, then the name, so nothing is ever cut.
 */
private fun showSingle(
    context: Context,
    views: RemoteViews,
    category: WidgetCategory,
    settings: BudgetDisplaySettings?,
    sizeDp: SizeF,
    headerDp: Float,
) {
    val textWidth = sizeDp.width - WIDGET_SIDES_DP
    val amount = fitAmount(context, formatBudgetCurrency(category.balanceMinor, settings), SINGLE_AMOUNT_SP, textWidth)
    val overspent = category.balanceMinor < 0
    if (overspent) {
        views.showAmount(R.id.widget_single_amount_negative, R.id.widget_single_amount, amount)
    } else {
        views.showAmount(R.id.widget_single_amount, R.id.widget_single_amount_negative, amount)
    }
    val room = sizeDp.height - WIDGET_ENDS_DP - amount.heightDp
    val full = if (overspent) context.getString(R.string.widget_category_overspent, category.name) else category.name
    val captionHeight = { text: String -> wrappedHeightDp(context, text, CAPTION_SP, bold = false, widthDp = textWidth) }
    val showsTitle = headerDp + captionHeight(full) <= room
    val caption = if (showsTitle || captionHeight(full) <= room) full else category.name
    val showsCaption = showsTitle || captionHeight(caption) <= room
    views.setViewVisibility(R.id.widget_title, if (showsTitle) View.VISIBLE else View.GONE)
    views.setTextViewText(R.id.widget_single_caption, caption)
    views.setViewVisibility(R.id.widget_single_caption, if (showsCaption) View.VISIBLE else View.GONE)
}

/** The header's height: the add button's, or the title's once it wraps beside the button, or alone when [compact]. */
private fun categoryHeaderDp(
    context: Context,
    widthDp: Float,
    compact: Boolean,
): Float {
    val title = context.getString(R.string.widget_category_title)
    val button = if (compact) 0f else ADD_BUTTON_DP
    return maxOf(button, wrappedHeightDp(context, title, TITLE_SP, bold = true, widthDp = widthDp - WIDGET_SIDES_DP - button))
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
private const val ADD_BUTTON_DP = 40f
private const val ADD_REQUEST = 1
private const val SINGLE_AMOUNT_SP = 24f
private const val CAPTION_SP = 12f
