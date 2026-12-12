package app.tandemforactual.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetWidgetSummary
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** The widget's layouts by the smallest size, in dp, each one needs; the launcher shows the largest that fits. */
internal enum class BudgetWidgetSize(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val layout: Int,
    val readySp: Float,
    val spentSp: Float,
    val columns: Int,
) {
    SMALL(180f, 110f, R.layout.widget_budget_small, 24f, 0f, 1),
    MEDIUM(250f, 110f, R.layout.widget_budget, 24f, 18f, 2),
    LARGE(250f, 200f, R.layout.widget_budget_large, 34f, 20f, 1),
    ;

    companion object {
        fun of(
            widthDp: Float,
            heightDp: Float,
        ): BudgetWidgetSize = entries.lastOrNull { widthDp >= it.minWidthDp && heightDp >= it.minHeightDp } ?: SMALL
    }
}

/** One widget's views: a size map the launcher picks from on Android 12+, or the layout its reported size fits before that. */
internal fun budgetWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: BudgetWidgetSummary?,
): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return RemoteViews(BudgetWidgetSize.entries.associate { SizeF(it.minWidthDp, it.minHeightDp) to budgetViews(context, summary, it) })
    }
    val options = manager.getAppWidgetOptions(id)
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val size = if (width == 0 || height == 0) BudgetWidgetSize.MEDIUM else BudgetWidgetSize.of(width.toFloat(), height.toFloat())
    return budgetViews(context, summary, size)
}

internal fun budgetViews(
    context: Context,
    summary: BudgetWidgetSummary?,
    size: BudgetWidgetSize,
): RemoteViews {
    val views = RemoteViews(context.packageName, size.layout)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, 0))
    views.setOnClickPendingIntent(R.id.widget_add, openApp(context, ACTION_ADD_TRANSACTION, 1))
    val name = summary?.let { it.budgetName ?: context.getString(R.string.widget_budget_fallback) }
    views.setTextViewText(R.id.widget_budget_name, name ?: "Tandem")
    val locked = summary == null || summary.amountsHidden
    views.setViewVisibility(R.id.widget_locked, if (locked) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_amounts, if (locked) View.GONE else View.VISIBLE)
    views.setTextViewText(
        R.id.widget_locked,
        context.getString(
            when {
                summary == null -> R.string.widget_choose_budget
                summary.locked -> R.string.widget_locked
                else -> R.string.widget_see_budget
            },
        ),
    )
    if (!locked) {
        val ready = summary.readyToAssignMinor
        val negative = ready != null && ready < 0
        val columnWidth = budgetColumnDp(size)
        val readyText = fitAmount(context, formatAmount(ready, summary.displaySettings), size.readySp, columnWidth)
        views.setTextViewText(
            R.id.widget_ready_label,
            context.getString(if (summary.tracking) R.string.widget_saved_this_month else R.string.widget_ready_to_assign),
        )
        if (negative) {
            views.showAmount(R.id.widget_ready_negative, R.id.widget_ready, readyText)
        } else {
            views.showAmount(R.id.widget_ready, R.id.widget_ready_negative, readyText)
        }
        if (size != BudgetWidgetSize.SMALL) {
            val spent = formatAmount(summary.spentMinor, summary.displaySettings)
            views.setAmount(R.id.widget_spent, fitAmount(context, spent, size.spentSp, columnWidth))
        }
    }
    return views
}

/** The width, in dp, each amount column of [size] has, less the gap between columns. */
internal fun budgetColumnDp(size: BudgetWidgetSize): Float =
    (size.minWidthDp - BUDGET_SIDES_DP - BUDGET_COLUMN_GAP_DP * (size.columns - 1)) / size.columns

/** Opens Tandem, or runs [action] in it; [accountId] starts a new transaction in that account. */
internal fun openApp(
    context: Context,
    action: String?,
    requestCode: Int,
    accountId: String? = null,
): PendingIntent {
    val intent =
        Intent(context, MainActivity::class.java)
            .setAction(action ?: Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    accountId?.let { intent.putExtra(EXTRA_WIDGET_ACCOUNT, it) }
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

private fun formatAmount(
    minor: Long?,
    settings: BudgetDisplaySettings?,
): String = minor?.let { formatBudgetCurrency(it, settings) } ?: "—"

private const val BUDGET_SIDES_DP = 30f
internal const val BUDGET_COLUMN_GAP_DP = 12f
