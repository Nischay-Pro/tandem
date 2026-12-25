@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SideBySideOrStacked
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isTightWidth
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_assets_amount
import app.tandemforactual.ui.generated.resources.reports_budgeted_amount
import app.tandemforactual.ui.generated.resources.reports_debts_amount
import app.tandemforactual.ui.generated.resources.reports_details
import app.tandemforactual.ui.generated.resources.reports_income_amount
import app.tandemforactual.ui.generated.resources.reports_monthly_history
import app.tandemforactual.ui.generated.resources.reports_net_amount
import app.tandemforactual.ui.generated.resources.reports_over_budget
import app.tandemforactual.ui.generated.resources.reports_spending_amount
import app.tandemforactual.ui.generated.resources.reports_spent_amount
import app.tandemforactual.ui.generated.resources.reports_view_category_activity
import app.tandemforactual.ui.generated.resources.reports_view_month_transactions
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReportDataTable(
    kind: ReportKind,
    data: ReportDataBundle,
    drillDown: ReportDrillDownTarget,
) {
    val openMonth: (MonthlyMoneyPoint) -> Unit = { point -> reportMonthDrillDown(point)?.let(drillDown::open) }
    SectionCard(stringResource(if (kind == ReportKind.NET_WORTH) Res.string.reports_monthly_history else Res.string.reports_details)) {
        when (kind) {
            ReportKind.SPENDING_BY_CATEGORY -> {
                data.categories.forEachIndexed { index, point ->
                    if (index > 0) DividerLine()
                    ListRow(
                        point.category,
                        trailing = data.money(point.spendingMinor),
                        leading = RowLeading.Category(point.categoryId, point.category),
                        onClick = { drillDown.openActivity(point.categoryId, point.category, drillDown.window) },
                    )
                }
            }

            ReportKind.SPENDING_OVER_TIME -> {
                monthlyPoints(kind, data).forEachIndexed { index, point ->
                    if (index > 0) DividerLine()
                    ListRow(point.month, trailing = data.money(point.spendingMinor), onClick = {
                        openMonth(point)
                    }, leading = RowLeading.Icon(Lucide.CalendarDays))
                }
            }

            ReportKind.INCOME_AND_SPENDING -> {
                monthlyPoints(kind, data).forEachIndexed { index, point ->
                    if (index > 0) DividerLine()
                    IncomeAndSpendingTableRow(point, data) { openMonth(point) }
                }
            }

            ReportKind.BUDGETED_AND_SPENT -> {
                data.budgetedSpent.forEachIndexed { index, point ->
                    if (index > 0) DividerLine()
                    BudgetedSpentTableRow(point, data) {
                        drillDown.openActivity(point.categoryId, point.category, drillDown.window)
                    }
                }
            }

            ReportKind.NET_WORTH -> {
                NetWorthTable(data)
            }
        }
    }
}

@Composable
private fun NetWorthTable(data: ReportDataBundle) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
        contentPadding = PaddingValues(bottom = TandemSpacing.small),
    ) {
        itemsIndexed(data.netWorth, key = { _, point -> point.monthId }) { index, point ->
            if (index > 0) DividerLine()
            NetWorthTableRow(point, data)
        }
    }
}

/** A table row that opens the transactions behind it. */
private fun Modifier.reportRowClick(
    label: String,
    onClick: () -> Unit,
): Modifier =
    fillMaxWidth()
        .clip(RoundedCornerShape(TandemShapes.control))
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
        .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium)

@Composable
private fun TableRowTitle(
    title: String,
    trailing: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.action,
            fontWeight = FontWeight.Medium,
        )
        trailing()
        Icon(
            Lucide.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium),
            tint = tandemPalette.muted,
        )
    }
}

@Composable
private fun NetWorthTableRow(
    point: NetWorthPoint,
    data: ReportDataBundle,
) {
    val assets = point.allAccountsAssetsMinor
    val debts = point.allAccountsDebtsMinor
    val digits = data.displaySettings?.currencyFractionDigits ?: 2
    Column(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium)) {
        Text(point.month, color = tandemPalette.text, fontSize = TandemTypography.action, fontWeight = FontWeight.Medium)
        Text(
            amountAnnotatedString(data.money(assets - debts), digits),
            style = tabularTextStyle,
            color = netAmountColor(assets - debts),
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            amountAnnotatedString(stringResource(Res.string.reports_assets_amount, data.money(assets)), digits),
            style = tabularTextStyle,
            color = tandemPalette.positive,
            fontSize = TandemTypography.caption,
        )
        Text(
            amountAnnotatedString(stringResource(Res.string.reports_debts_amount, data.money(debts)), digits),
            style = tabularTextStyle,
            color = tandemPalette.negative,
            fontSize = TandemTypography.caption,
        )
    }
}

@Composable
private fun TableAmountPair(
    start: String,
    end: String,
    digits: Int,
) {
    val palette = tandemPalette
    SideBySideOrStacked(
        listOf(
            { box ->
                Text(
                    amountAnnotatedString(start, digits),
                    style = tabularTextStyle,
                    modifier = box,
                    color = palette.positive,
                    fontSize = TandemTypography.caption,
                )
            },
            { box ->
                Text(
                    amountAnnotatedString(end, digits),
                    style = tabularTextStyle,
                    modifier = box,
                    color = palette.negative,
                    fontSize = TandemTypography.caption,
                    textAlign = if (isTightWidth()) TextAlign.Start else TextAlign.End,
                )
            },
        ),
    )
}

@Composable
private fun IncomeAndSpendingTableRow(
    point: MonthlyMoneyPoint,
    data: ReportDataBundle,
    onClick: () -> Unit,
) {
    val digits = data.displaySettings?.currencyFractionDigits ?: 2
    Column(Modifier.reportRowClick(stringResource(Res.string.reports_view_month_transactions, point.month), onClick)) {
        TableRowTitle(point.month)
        TableAmountPair(
            stringResource(Res.string.reports_income_amount, data.money(point.incomeMinor)),
            stringResource(Res.string.reports_spending_amount, data.money(point.spendingMinor)),
            digits,
        )
        Text(
            amountAnnotatedString(stringResource(Res.string.reports_net_amount, data.money(point.netMinor)), digits),
            style = tabularTextStyle,
            color = netAmountColor(point.netMinor),
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun BudgetedSpentTableRow(
    point: BudgetedSpentPoint,
    data: ReportDataBundle,
    onClick: () -> Unit,
) {
    val digits = data.displaySettings?.currencyFractionDigits ?: 2
    Column(Modifier.reportRowClick(stringResource(Res.string.reports_view_category_activity, maskedName(point.category)), onClick)) {
        TableRowTitle(maskedName(point.category)) {
            if (point.isOverBudget) {
                Icon(
                    Lucide.CircleAlert,
                    contentDescription = stringResource(Res.string.reports_over_budget),
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = tandemPalette.warning,
                )
            }
        }
        TableAmountPair(
            stringResource(Res.string.reports_budgeted_amount, data.money(point.budgetedMinor)),
            stringResource(Res.string.reports_spent_amount, data.money(point.spentMinor)),
            digits,
        )
        if (point.isOverBudget) {
            Text(stringResource(Res.string.reports_over_budget), color = tandemPalette.warning, fontSize = TandemTypography.caption)
        }
    }
}
