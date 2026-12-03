@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.tandemPalette

internal fun positiveAmount(value: Long): Long = if (value < 0L) -value else value

internal const val REPORT_HIDDEN_AMOUNT = "•••"

/** An amount on the custom report screens, or a mask while Hide amounts is on. */
internal fun AppState.reportMoney(amountMinor: Long): String = if (privacyModeEnabled) REPORT_HIDDEN_AMOUNT else formatCurrency(amountMinor)

/** An amount as the reports show it, or a mask while Hide amounts is on. */
internal fun ReportDataBundle.money(amountMinor: Long): String =
    if (hideAmounts) REPORT_HIDDEN_AMOUNT else formatReportCurrency(amountMinor, displaySettings)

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
): String {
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
            spendingOverTimeSummary(monthlySpendingAverage(monthly), format, ::formatInteger)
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
                "Net worth is unavailable for this period."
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

internal fun reportChartDescription(
    kind: ReportKind,
    data: ReportDataBundle,
): String =
    "${kind.title}. ${reportSummary(kind, data)} " +
        when (kind) {
            ReportKind.SPENDING_BY_CATEGORY -> {
                data.categories.joinToString {
                    "${it.category}: ${data.money(it.spendingMinor)}"
                }
            }

            ReportKind.SPENDING_OVER_TIME -> {
                monthlyPoints(kind, data).joinToString {
                    "${it.month}: ${data.money(it.spendingMinor)}"
                }
            }

            ReportKind.INCOME_AND_SPENDING -> {
                monthlyPoints(kind, data).joinToString {
                    "${it.month}: income ${data.money(it.incomeMinor)}, spending ${data.money(it.spendingMinor)}"
                }
            }

            ReportKind.BUDGETED_AND_SPENT -> {
                data.budgetedSpent.joinToString {
                    "${it.category}: budgeted ${data.money(it.budgetedMinor)}, spent ${data.money(it.spentMinor)}"
                }
            }

            ReportKind.NET_WORTH -> {
                data.netWorth.joinToString { point ->
                    val assets = point.allAccountsAssetsMinor
                    val debts = point.allAccountsDebtsMinor
                    val value = assets - debts
                    "${point.month}: net worth ${data.money(value)}, assets ${data.money(assets)}, debts ${data.money(debts)}"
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
