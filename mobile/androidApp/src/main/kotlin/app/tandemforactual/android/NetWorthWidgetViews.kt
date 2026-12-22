package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.tandemforactual.data.store.NetWorthWidgetSummary
import app.tandemforactual.ui.core.format.formatBudgetCurrency

/** The net worth widget: the total in large type, with what the accounts hold and owe under it. */
internal fun netWorthWidgetViews(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    summary: NetWorthWidgetSummary?,
): RemoteViews = sizedWidgetViews(manager, id, fallbackWidthDp = 180f, fallbackHeightDp = 110f) { netWorthViews(context, summary, it) }

/**
 * The widget at one size: the total sized to fit, then the missing-rate notice and the assets and debts line, each only
 * when there is room for it; the notice comes first.
 */
internal fun netWorthViews(
    context: Context,
    summary: NetWorthWidgetSummary?,
    sizeDp: SizeF,
): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_net_worth)
    views.setOnClickPendingIntent(android.R.id.background, openApp(context, null, NET_WORTH_REQUEST))
    val title = netWorthTitle(context, summary)
    views.setTextViewText(R.id.widget_budget_name, title)
    val hidden = summary == null || summary.amountsHidden
    views.setViewVisibility(R.id.widget_budget_name, View.VISIBLE)
    views.setViewVisibility(R.id.widget_locked, View.GONE)
    views.setViewVisibility(R.id.widget_amounts, if (hidden) View.GONE else View.VISIBLE)
    if (hidden) {
        val message =
            when {
                summary == null -> R.string.widget_choose_budget
                summary.locked -> R.string.widget_locked
                else -> R.string.widget_see_net_worth
            }
        views.showMessage(context, context.getString(message), netWorthRoom(context, title, sizeDp))
    }
    if (summary != null && !hidden) showNetWorth(context, views, summary, title, sizeDp)
    return views
}

private fun netWorthRoom(
    context: Context,
    title: String,
    sizeDp: SizeF,
): MessageRoom {
    val textWidth = sizeDp.width - NET_WORTH_SIDES_DP
    val header = wrappedHeightDp(context, title, TITLE_SP, bold = true, widthDp = textWidth)
    return MessageRoom(title, listOf(R.id.widget_budget_name), header, textWidth, sizeDp.height - NET_WORTH_ENDS_DP)
}

private fun showNetWorth(
    context: Context,
    views: RemoteViews,
    summary: NetWorthWidgetSummary,
    title: String,
    sizeDp: SizeF,
) {
    val total = summary.netWorthMinor
    val textWidth = sizeDp.width - NET_WORTH_SIDES_DP
    val amount = fitAmount(context, total?.let { formatBudgetCurrency(it, summary.displaySettings) } ?: "—", TOTAL_SP, textWidth)
    if (total != null && total < 0) {
        views.showAmount(R.id.widget_net_worth_negative, R.id.widget_net_worth, amount)
    } else {
        views.showAmount(R.id.widget_net_worth, R.id.widget_net_worth_negative, amount)
    }
    val detail = netWorthDetail(context, summary)
    views.setTextViewText(R.id.widget_net_worth_detail, detail)
    val notice = missingRatesNotice(context, summary)
    views.setTextViewText(R.id.widget_net_worth_missing_rates, notice.orEmpty())
    val used = wrappedHeightDp(context, title, TITLE_SP, bold = true, widthDp = textWidth) + amount.heightDp
    val room = sizeDp.height - NET_WORTH_ENDS_DP - used
    val noticeHeight = notice?.let { wrappedHeightDp(context, it, DETAIL_SP, bold = false, widthDp = textWidth) }?.takeIf { it <= room }
    val noticeFits = noticeHeight != null
    val fits = wrappedHeightDp(context, detail, DETAIL_SP, bold = false, widthDp = textWidth) <= room - (noticeHeight ?: 0f)
    views.setViewVisibility(R.id.widget_net_worth_missing_rates, if (noticeFits) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_net_worth_detail, if (fits) View.VISIBLE else View.GONE)
    val shown = if (total != null && total < 0) R.id.widget_net_worth_negative else R.id.widget_net_worth
    val unseen = listOfNotNull(detail.takeUnless { fits }, notice.takeUnless { noticeFits })
    views.setContentDescription(shown, spokenWith(amount.spoken, unseen))
}

/** "Net worth · Home", or just "Net worth" before a budget is open. */
private fun netWorthTitle(
    context: Context,
    summary: NetWorthWidgetSummary?,
): String {
    summary ?: return context.getString(R.string.widget_net_worth_label)
    val name = summary.budgetName ?: context.getString(R.string.widget_budget_fallback)
    return context.getString(R.string.widget_net_worth_title, name)
}

/** "Assets $2,500 · Debts $400", the line under the total. */
internal fun netWorthDetail(
    context: Context,
    summary: NetWorthWidgetSummary,
): String {
    fun amount(minor: Long?) = minor?.let { formatBudgetCurrency(it, summary.displaySettings) } ?: "—"
    return context.getString(R.string.widget_net_worth_detail, amount(summary.assetsMinor), amount(summary.debtsMinor))
}

/** "Leaves out CAD until you add a rate" when a currency has no exchange rate, as Home notes it, or null when every account counts. */
internal fun missingRatesNotice(
    context: Context,
    summary: NetWorthWidgetSummary,
): String? =
    summary.missingRates
        .takeIf { it.isNotEmpty() }
        ?.let { context.getString(R.string.widget_net_worth_missing_rates, it.joinToString()) }

private const val NET_WORTH_REQUEST = 7
private const val NET_WORTH_SIDES_DP = 36f
private const val NET_WORTH_ENDS_DP = 30f
private const val TOTAL_SP = 24f
private const val DETAIL_SP = 12f
