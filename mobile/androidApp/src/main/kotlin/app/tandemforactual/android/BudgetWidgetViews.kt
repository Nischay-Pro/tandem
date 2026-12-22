package app.tandemforactual.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetWidgetSummary
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** One widget's views at each size it may show at. */
internal fun budgetWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: BudgetWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, id, fallbackWidthDp = 250f, fallbackHeightDp = 110f) { budgetViews(context, summary, it) }

internal fun budgetViews(
    context: Context,
    summary: BudgetWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val name = if (summary == null) "Tandem" else summary.budgetName ?: context.getString(R.string.widget_budget_fallback)
    val message = budgetMessage(summary)?.let { context.getString(it) }
    val text =
        BudgetWidgetText(
            name = name,
            ready = formatAmount(summary?.readyToAssignMinor, summary?.displaySettings),
            readyLabel =
                context.getString(
                    if (summary?.tracking == true) R.string.widget_saved_this_month else R.string.widget_ready_to_assign,
                ),
            spent = formatAmount(summary?.spentMinor, summary?.displaySettings),
            spentLabel = context.getString(R.string.widget_spent_this_month),
            message = message,
        )
    val plan = planBudget(PaintMeasure(context), text, sizeDp.width, sizeDp.height)
    val views = RemoteViews(context.packageName, plan.size?.layout ?: R.layout.widget_budget_short)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, 0))
    views.setOnClickPendingIntent(R.id.widget_add, openApp(context, ACTION_ADD_TRANSACTION, 1))
    if (plan.size != null) views.setTextViewText(R.id.widget_budget_name, name)
    views.setViewVisibility(R.id.widget_add, if (plan.addButton) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_locked, if (message != null) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_amounts, if (message != null) View.GONE else View.VISIBLE)
    message?.let { views.setTextViewText(R.id.widget_locked, it) }
    views.setTextViewTextSize(R.id.widget_locked, TypedValue.COMPLEX_UNIT_SP, plan.messageSp)
    if (message == null) views.showBudget(text, plan, negative = (summary?.readyToAssignMinor ?: 0) < 0)
    return views
}

/** Why the widget shows no amounts, or null when it has some to show. */
@StringRes
private fun budgetMessage(summary: BudgetWidgetSummary?): Int? =
    when {
        summary == null -> R.string.widget_choose_budget
        summary.locked && summary.amountsHidden -> R.string.widget_locked
        summary.amountsHidden -> R.string.widget_see_budget
        else -> null
    }

private fun RemoteViews.showBudget(
    text: BudgetWidgetText,
    plan: BudgetWidgetPlan,
    negative: Boolean,
) {
    val (shown, hidden) =
        if (negative) R.id.widget_ready_negative to R.id.widget_ready else R.id.widget_ready to R.id.widget_ready_negative
    showAmount(shown, hidden, plan.ready)
    setTextViewText(R.id.widget_ready_label, text.readyLabel)
    plan.spent?.let { setAmount(R.id.widget_spent, it) }
    if (plan.size != null) return
    setViewVisibility(R.id.widget_ready_label, if (plan.labels) View.VISIBLE else View.GONE)
    setViewVisibility(R.id.widget_spent_column, if (plan.spent == null) View.GONE else View.VISIBLE)
    val left =
        listOfNotNull(
            text.name,
            text.readyLabel.takeUnless { plan.labels },
            "${text.spentLabel} ${text.spent}".takeIf { plan.spent == null },
        )
    setContentDescription(shown, spokenWith(plan.ready.spoken, left))
}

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
