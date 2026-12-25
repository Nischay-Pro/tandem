@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_chart_description
import app.tandemforactual.ui.generated.resources.reports_chart_point_budgeted_spent
import app.tandemforactual.ui.generated.resources.reports_chart_point_income_spending
import app.tandemforactual.ui.generated.resources.reports_chart_point_net_worth
import app.tandemforactual.ui.generated.resources.reports_chart_point_value
import app.tandemforactual.ui.generated.resources.reports_summary_net_worth_unavailable
import org.jetbrains.compose.resources.stringResource

internal fun positiveAmount(value: Long): Long = if (value < 0L) -value else value

/** An amount as the reports show it, or a mask while Hide amounts is on. */
internal fun ReportDataBundle.money(amountMinor: Long): String =
    if (hideAmounts) HIDDEN_AMOUNT else formatReportCurrency(amountMinor, displaySettings)

internal fun reportHasNoData(
    kind: ReportKind,
    data: ReportDataBundle,
): Boolean {
    val monthly = monthlyPoints(kind, data)
    return when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            data.categories.isEmpty()
        }

        ReportKind.SPENDING_OVER_TIME, ReportKind.INCOME_AND_SPENDING -> {
            monthly.isEmpty() || monthly.all { it.incomeMinor == 0L && it.spendingMinor == 0L }
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            data.budgetedSpent.isEmpty()
        }

        ReportKind.NET_WORTH -> {
            data.netWorth.isEmpty()
        }
    }
}

/** [state] for one report: empty once loaded when that report has nothing to show. */
internal fun reportKindState(
    kind: ReportKind,
    state: LoadState<ReportDataBundle>,
): LoadState<ReportDataBundle> = if (state is LoadState.Ready && reportHasNoData(kind, state.value)) LoadState.Empty else state

internal fun monthlyPoints(
    kind: ReportKind,
    data: ReportDataBundle,
): List<MonthlyMoneyPoint> = if (kind == ReportKind.INCOME_AND_SPENDING) data.incomeAndSpending else data.monthly

internal fun reportSummary(
    kind: ReportKind,
    data: ReportDataBundle,
): UiText {
    val format: (Long) -> String = data::money
    val monthly = monthlyPoints(kind, data)
    return when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            categorySpendingSummary(
                data.categories.sumOf(CategorySpendingPoint::spendingMinor),
                data.categories.size,
                format,
                ::formatInteger,
            )
        }

        ReportKind.SPENDING_OVER_TIME -> {
            spendingOverTimeSummary(monthlySpendingAverage(monthly, data.currentPeriod), format, ::formatInteger)
        }

        ReportKind.INCOME_AND_SPENDING -> {
            incomeSpendingSummary(monthly.sumOf(MonthlyMoneyPoint::netMinor))
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            budgetedSpentSummary(
                data.budgetedSpent.sumOf(BudgetedSpentPoint::budgetedMinor),
                data.budgetedSpent.sumOf(BudgetedSpentPoint::spentMinor),
                format,
            )
        }

        ReportKind.NET_WORTH -> {
            val point = data.netWorth.lastOrNull()
            if (point == null) {
                uiText(Res.string.reports_summary_net_worth_unavailable)
            } else {
                netWorthSummary(point.allAccountsMinor, point.month, format)
            }
        }
    }
}

@Composable
internal fun reportSummaryColor(
    kind: ReportKind,
    data: ReportDataBundle,
): androidx.compose.ui.graphics.Color =
    if (kind != ReportKind.INCOME_AND_SPENDING) {
        tandemPalette.muted
    } else {
        when (monthlyPoints(kind, data).sumOf(MonthlyMoneyPoint::netMinor).compareTo(0L)) {
            1 -> tandemPalette.positive
            -1 -> tandemPalette.negative
            else -> tandemPalette.muted
        }
    }

/** The chart's spoken description: its title, its summary, then each point. */
@Composable
internal fun reportChartDescription(
    kind: ReportKind,
    data: ReportDataBundle,
): String =
    stringResource(
        Res.string.reports_chart_description,
        stringResource(kind.title),
        reportSummary(kind, data).resolve(),
        reportChartPoints(kind, data).map { it.resolve() }.joinToString(),
    )

internal fun reportChartPoints(
    kind: ReportKind,
    data: ReportDataBundle,
): List<UiText> =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            data.categories.map { uiText(Res.string.reports_chart_point_value, named(it.category), data.money(it.spendingMinor)) }
        }

        ReportKind.SPENDING_OVER_TIME -> {
            monthlyPoints(kind, data).map { "${it.month}: ${data.money(it.spendingMinor)}".asUiText() }
        }

        ReportKind.INCOME_AND_SPENDING -> {
            monthlyPoints(kind, data).map {
                uiText(Res.string.reports_chart_point_income_spending, it.month, data.money(it.incomeMinor), data.money(it.spendingMinor))
            }
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            data.budgetedSpent.map {
                uiText(
                    Res.string.reports_chart_point_budgeted_spent,
                    named(it.category),
                    data.money(it.budgetedMinor),
                    data.money(it.spentMinor),
                )
            }
        }

        ReportKind.NET_WORTH -> {
            data.netWorth.map { point ->
                val assets = point.allAccountsAssetsMinor
                val debts = point.allAccountsDebtsMinor
                uiText(
                    Res.string.reports_chart_point_net_worth,
                    point.month,
                    data.money(assets - debts),
                    data.money(assets),
                    data.money(debts),
                )
            }
        }
    }

@Composable
internal fun netAmountColor(amountMinor: Long): androidx.compose.ui.graphics.Color =
    when {
        amountMinor > 0L -> tandemPalette.positive
        amountMinor < 0L -> tandemPalette.negative
        else -> tandemPalette.muted
    }

internal fun List<Long>.averageLong(): Long = if (isEmpty()) 0L else sum() / size
