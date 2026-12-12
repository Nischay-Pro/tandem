package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.MonthlySpendingWidgetSummary
import app.tandemforactual.data.store.SpendingCategory
import app.tandemforactual.data.store.spendingChangeMinor
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** This month's spending in large type, how it compares with last month, and the categories that took the most. */
internal fun monthlySpendingWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: MonthlySpendingWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, id, SizeF(250f, 180f)) { monthlySpendingViews(context, summary, it) }

/** The widget at one size: as many top categories as fit under the total once their names wrap. */
internal fun monthlySpendingViews(
    context: Context,
    summary: MonthlySpendingWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_spending)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, SPENDING_REQUEST))
    val hidden = summary == null || summary.amountsHidden
    views.setViewVisibility(R.id.widget_locked, if (hidden) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_amounts, if (hidden) View.GONE else View.VISIBLE)
    views.setTextViewText(
        R.id.widget_locked,
        context.getString(
            when {
                summary == null -> R.string.widget_choose_budget
                summary.locked -> R.string.widget_locked
                else -> R.string.widget_see_spending
            },
        ),
    )
    if (summary != null && !hidden) {
        val settings = summary.displaySettings
        val spent = summary.spentMinor?.let { formatBudgetCurrency(it, settings) } ?: "—"
        views.setTextViewText(R.id.widget_spent, spent)
        val compared = spendingComparison(context, summary.spentMinor, summary.lastMonthSpentMinor, settings)
        views.setTextViewText(R.id.widget_spent_compared, compared)
        views.removeAllViews(R.id.widget_rows)
        val textWidth = sizeDp.width - WIDGET_SIDES_DP
        val title = titleHeightDp(context, context.getString(R.string.widget_spending_label), sizeDp.width)
        val total = SPENT_GAP_DP + wrappedHeightDp(context, spent, SPENT_SP, bold = true, widthDp = textWidth)
        val comparison = wrappedHeightDp(context, compared, COMPARED_SP, bold = false, widthDp = textWidth) + TITLE_GAP_DP
        val height = sizeDp.height - WIDGET_ENDS_DP - title - total - comparison
        val amount = { category: SpendingCategory -> formatBudgetCurrency(category.spentMinor, settings) }
        rowsThatFit(context, summary.topCategories, sizeDp.width, height, minimum = 0) { it.name to amount(it) }.forEach { category ->
            val row = RemoteViews(context.packageName, R.layout.widget_category_row)
            row.setTextViewText(R.id.widget_row_name, category.name)
            row.setTextViewText(R.id.widget_row_amount, amount(category))
            views.addView(R.id.widget_rows, row)
        }
    }
    return views
}

/** How this month's spending compares with last month's, as the widget's second line. */
internal fun spendingComparison(
    context: Context,
    spentMinor: Long?,
    lastMonthMinor: Long?,
    settings: BudgetDisplaySettings?,
): String {
    val change = spendingChangeMinor(spentMinor, lastMonthMinor) ?: return context.getString(R.string.widget_spent_this_month)
    val difference = formatBudgetCurrency(kotlin.math.abs(change), settings)
    return context.getString(if (change > 0) R.string.widget_spent_more else R.string.widget_spent_less, difference)
}

private const val SPENDING_REQUEST = 9
private const val SPENT_SP = 24f
private const val SPENT_GAP_DP = 4f
private const val COMPARED_SP = 12f
