package app.tandemforactual.ui.feature.reports
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_summary_average_monthly
import app.tandemforactual.ui.generated.resources.reports_summary_budgeted_spent
import app.tandemforactual.ui.generated.resources.reports_summary_category_spending
import app.tandemforactual.ui.generated.resources.reports_summary_earning_less
import app.tandemforactual.ui.generated.resources.reports_summary_earning_more
import app.tandemforactual.ui.generated.resources.reports_summary_earning_same
import app.tandemforactual.ui.generated.resources.reports_summary_net_worth
import app.tandemforactual.ui.generated.resources.reports_summary_no_monthly_spending
import app.tandemforactual.ui.generated.resources.reports_summary_spending_so_far

internal fun categorySpendingSummary(
    totalMinor: Long,
    categoryCount: Int,
    formatCurrency: (Long) -> String,
    formatCount: (Int) -> String,
): UiText =
    pluralUiText(
        Res.plurals.reports_summary_category_spending,
        categoryCount,
        formatCurrency(totalMinor),
        formatCount(categoryCount),
    )

internal fun spendingOverTimeSummary(
    average: MonthlySpendingAverage?,
    formatCurrency: (Long) -> String,
    formatCount: (Int) -> String,
): UiText =
    when {
        average == null -> {
            uiText(Res.string.reports_summary_no_monthly_spending)
        }

        average.isCurrentMonthSoFar -> {
            uiText(Res.string.reports_summary_spending_so_far, formatCurrency(average.averageMinor))
        }

        else -> {
            pluralUiText(
                Res.plurals.reports_summary_average_monthly,
                average.monthCount,
                formatCurrency(average.averageMinor),
                formatCount(average.monthCount),
            )
        }
    }

internal fun incomeSpendingSummary(netMinor: Long): UiText =
    when {
        netMinor < 0L -> uiText(Res.string.reports_summary_earning_less)
        netMinor > 0L -> uiText(Res.string.reports_summary_earning_more)
        else -> uiText(Res.string.reports_summary_earning_same)
    }

internal fun budgetedSpentSummary(
    budgetedMinor: Long,
    spentMinor: Long,
    formatCurrency: (Long) -> String,
): UiText = uiText(Res.string.reports_summary_budgeted_spent, formatCurrency(spentMinor), formatCurrency(budgetedMinor))

internal fun netWorthSummary(
    netWorthMinor: Long,
    month: String,
    formatCurrency: (Long) -> String,
): UiText = uiText(Res.string.reports_summary_net_worth, formatCurrency(netWorthMinor), month)
