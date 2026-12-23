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
): RemoteViews =
    sizedWidgetViews(manager, id, fallbackWidthDp = 250f, fallbackHeightDp = 180f) { monthlySpendingViews(context, summary, it) }

/** The widget at one size: as many top categories as fit under the total once their names wrap. */
internal fun monthlySpendingViews(
    context: Context,
    summary: MonthlySpendingWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_spending)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, SPENDING_REQUEST))
    val hidden = summary == null || summary.amountsHidden
    views.setViewVisibility(R.id.widget_budget_name, View.VISIBLE)
    views.setViewVisibility(R.id.widget_locked, View.GONE)
    views.setViewVisibility(R.id.widget_amounts, if (hidden) View.GONE else View.VISIBLE)
    if (hidden) {
        val message =
            when {
                summary == null -> R.string.widget_choose_budget
                summary.locked -> R.string.widget_locked
                else -> R.string.widget_see_spending
            }
        views.showMessage(
            context,
            context.getString(message),
            titledRoom(context, context.getString(R.string.widget_spending_label), sizeDp),
        )
    }
    if (summary != null && !hidden) {
        val settings = summary.displaySettings
        val textWidth = sizeDp.width - WIDGET_SIDES_DP
        val spent = fitAmount(context, summary.spentMinor?.let { formatBudgetCurrency(it, settings) } ?: "—", SPENT_SP, textWidth)
        views.setAmount(R.id.widget_spent, spent)
        val compared = spendingComparison(context, summary.spentMinor, summary.lastMonthSpentMinor, settings)
        views.setTextViewText(R.id.widget_spent_compared, compared)
        val title = titleHeightDp(context, context.getString(R.string.widget_spending_label), sizeDp.width)
        val above = sizeDp.height - WIDGET_ENDS_DP - title - SPENT_GAP_DP - spent.heightDp
        val comparison = wrappedHeightDp(context, compared, COMPARED_SP, bold = false, widthDp = textWidth) + TITLE_GAP_DP
        val comparedFits = comparison <= above
        views.setViewVisibility(R.id.widget_spent_compared, if (comparedFits) View.VISIBLE else View.GONE)
        val amount = { category: SpendingCategory -> formatBudgetCurrency(category.spentMinor, settings) }
        val items = summary.topCategories.map { it.name to amount(it) }
        val rows = rowsThatFit(context, summary.topCategories, sizeDp.width, above - comparison) { it.name to amount(it) }
        views.addRows(context, rows, R.id.widget_rows, items) { row, more -> amountRow(context, row.plan, negative = false, more) }
        val more = moreSpoken(items) { moreLead(context, it) }.takeIf { rows.isEmpty() }
        val hidden = listOfNotNull(compared.takeUnless { comparedFits }, more)
        views.setContentDescription(R.id.widget_spent, spokenWith(spent.spoken, hidden))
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
