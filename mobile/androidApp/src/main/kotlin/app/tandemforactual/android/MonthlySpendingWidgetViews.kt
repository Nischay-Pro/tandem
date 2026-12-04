package app.tandemforactual.android

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.MonthlySpendingWidgetSummary
import app.tandemforactual.data.store.spendingChangeMinor
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** This month's spending in large type, how it compares with last month, and the categories that took the most. */
internal fun monthlySpendingWidgetViews(
    context: Context,
    summary: MonthlySpendingWidgetSummary?,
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
        views.setTextViewText(R.id.widget_spent, summary.spentMinor?.let { formatBudgetCurrency(it, settings) } ?: "—")
        val compared = spendingComparison(context, summary.spentMinor, summary.lastMonthSpentMinor, settings)
        views.setTextViewText(R.id.widget_spent_compared, compared)
        views.removeAllViews(R.id.widget_rows)
        summary.topCategories.forEach { category ->
            val row = RemoteViews(context.packageName, R.layout.widget_category_row)
            row.setTextViewText(R.id.widget_row_name, category.name)
            row.setTextViewText(R.id.widget_row_amount, formatBudgetCurrency(category.spentMinor, settings))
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
