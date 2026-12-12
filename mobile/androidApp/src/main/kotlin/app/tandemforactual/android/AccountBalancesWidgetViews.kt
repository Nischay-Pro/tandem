package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.WidgetAccountBalance
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** One row per chosen account with its balance, debts in the negative colour; an empty widget opens its setup. */
internal fun accountBalancesWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    widgetId: Int,
    summary: AccountBalancesWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, widgetId, SizeF(180f, 110f)) { accountBalancesViews(context, widgetId, summary, it) }

/** The widget at one size: as many accounts as fit once their names wrap. */
internal fun accountBalancesViews(
    context: Context,
    widgetId: Int,
    summary: AccountBalancesWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_bills)
    val title = context.getString(R.string.widget_accounts_title)
    views.setTextViewText(R.id.widget_budget_name, title)
    val message = accountsMessage(summary)
    val needsSetup = summary != null && !summary.amountsHidden && summary.accounts.isEmpty()
    views.setOnClickPendingIntent(
        android.R.id.background,
        if (needsSetup) widgetSetup(context, widgetId) else openApp(context, null, ACCOUNTS_REQUEST),
    )
    views.setViewVisibility(R.id.widget_locked, if (message != null) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_rows, if (message == null) View.VISIBLE else View.GONE)
    message?.let { views.setTextViewText(R.id.widget_locked, context.getString(it)) }
    if (message == null && summary != null) {
        views.removeAllViews(R.id.widget_rows)
        val height = sizeDp.height - WIDGET_ENDS_DP - titleHeightDp(context, title, sizeDp.width) - TITLE_GAP_DP
        val balance = { account: WidgetAccountBalance -> formatBudgetCurrency(account.balanceMinor, summary.displaySettings) }
        rowsThatFit(context, summary.accounts, sizeDp.width, height, minimum = 1) { it.name to balance(it) }.forEach { account ->
            val row = RemoteViews(context.packageName, R.layout.widget_category_row)
            val owed = account.balanceMinor < 0
            val amount = balance(account)
            row.setTextViewText(R.id.widget_row_name, account.name)
            row.setTextViewText(R.id.widget_row_amount, amount)
            row.setTextViewText(R.id.widget_row_amount_negative, amount)
            row.setViewVisibility(R.id.widget_row_amount, if (owed) View.GONE else View.VISIBLE)
            row.setViewVisibility(R.id.widget_row_amount_negative, if (owed) View.VISIBLE else View.GONE)
            views.addView(R.id.widget_rows, row)
        }
    }
    return views
}

/** Why the widget shows no balances, or null when it has some to show. */
@StringRes
internal fun accountsMessage(summary: AccountBalancesWidgetSummary?): Int? =
    when {
        summary == null -> R.string.widget_choose_budget
        summary.locked -> R.string.widget_locked
        summary.amountsHidden -> R.string.widget_see_accounts
        summary.accounts.isEmpty() -> R.string.widget_choose_accounts
        else -> null
    }

private const val ACCOUNTS_REQUEST = 10
