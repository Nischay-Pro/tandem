package app.tandemforactual.android

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.MonthlySpendingWidgetSummary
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
        when {
            summary == null -> "Open Tandem to choose a budget."
            summary.locked -> LOCKED_WIDGET_TEXT
            else -> "Open Tandem to see your spending."
        },
    )
    if (summary != null && !hidden) {
        val settings = summary.displaySettings
        views.setTextViewText(R.id.widget_spent, summary.spentMinor?.let { formatBudgetCurrency(it, settings) } ?: "—")
        views.setTextViewText(R.id.widget_spent_compared, spendingComparison(summary.spentMinor, summary.lastMonthSpentMinor, settings))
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

/** "$90.00 less than last month", or just "Spent this month" when there's nothing to compare with. */
internal fun spendingComparison(
    spentMinor: Long?,
    lastMonthMinor: Long?,
    settings: BudgetDisplaySettings?,
): String {
    if (spentMinor == null || lastMonthMinor == null || spentMinor == lastMonthMinor) return "Spent this month"
    val difference = formatBudgetCurrency(kotlin.math.abs(spentMinor - lastMonthMinor), settings)
    return if (spentMinor > lastMonthMinor) "$difference more than last month" else "$difference less than last month"
}

private const val SPENDING_REQUEST = 9
