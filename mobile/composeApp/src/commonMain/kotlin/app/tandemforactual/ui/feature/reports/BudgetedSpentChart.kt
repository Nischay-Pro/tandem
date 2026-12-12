@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_month_budgeted
import app.tandemforactual.ui.generated.resources.home_month_income
import app.tandemforactual.ui.generated.resources.home_month_spent
import app.tandemforactual.ui.generated.resources.module_net_worth
import app.tandemforactual.ui.generated.resources.reports_average
import app.tandemforactual.ui.generated.resources.reports_over_budget
import app.tandemforactual.ui.generated.resources.reports_spending
import app.tandemforactual.ui.generated.resources.reports_view_category_activity
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetedSpentChart(
    data: ReportDataBundle,
    maxRows: Int?,
    onOpenCategoryActivity: (String, String) -> Unit,
) {
    val points = maxRows?.let { data.budgetedSpent.take(it) } ?: data.budgetedSpent
    val maximum = points.maxOfOrNull { maxOf(it.budgetedMinor, it.spentMinor) }?.coerceAtLeast(1L) ?: 1L
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        points.forEach { point ->
            val overBudget = stringResource(Res.string.reports_over_budget)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TandemShapes.control))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.reports_view_category_activity, point.category),
                        onClick = { onOpenCategoryActivity(point.categoryId, point.category) },
                    ).semantics { if (point.isOverBudget) stateDescription = overBudget }
                    .padding(vertical = TandemSpacing.extraSmall),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                ) {
                    Text(
                        point.category,
                        modifier = Modifier.weight(1f),
                        color = tandemPalette.text,
                        fontSize = TandemTypography.body,
                        fontWeight = FontWeight.Medium,
                    )
                    if (point.isOverBudget) {
                        Icon(
                            Lucide.CircleAlert,
                            contentDescription = null,
                            modifier = Modifier.size(TandemIconSize.medium),
                            tint = tandemPalette.warning,
                        )
                    }
                    Icon(
                        Lucide.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(TandemIconSize.medium),
                        tint = tandemPalette.muted,
                    )
                }
                BudgetedSpentValueBar(
                    stringResource(Res.string.home_month_budgeted),
                    point.budgetedMinor,
                    maximum,
                    tandemPalette.positive,
                    data,
                )
                BudgetedSpentValueBar(stringResource(Res.string.home_month_spent), point.spentMinor, maximum, tandemPalette.negative, data)
            }
        }
    }
}

@Composable
internal fun BudgetedSpentValueBar(
    label: String,
    valueMinor: Long,
    maxValueMinor: Long,
    color: Color,
    data: ReportDataBundle,
) {
    val trackColor = tandemPalette.raised
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = tandemPalette.muted, fontSize = TandemTypography.caption, modifier = Modifier.width(76.dp))
            Text(
                amountAnnotatedString(data.money(valueMinor), data.displaySettings?.currencyFractionDigits ?: 2),
                style = tabularTextStyle,
                color = color,
                fontSize = TandemTypography.caption,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val fraction = (valueMinor.toDouble() / maxValueMinor.coerceAtLeast(1L).toDouble()).toFloat().coerceIn(0f, 1f)
            val cornerRadius = CornerRadius(TandemShapes.small.toPx())
            drawRoundRect(trackColor, cornerRadius = cornerRadius)
            if (fraction > 0f) {
                drawRoundRect(color, size = Size(size.width * fraction, size.height), cornerRadius = cornerRadius)
            }
        }
    }
}

private class ReportLegendItem(
    val label: String,
    val color: Color,
    val hatched: Boolean = false,
    val dashed: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportLegend(
    kind: ReportKind,
    data: ReportDataBundle,
) {
    val palette = tandemPalette
    val items =
        when (kind) {
            ReportKind.SPENDING_BY_CATEGORY -> {
                emptyList()
            }

            ReportKind.SPENDING_OVER_TIME -> {
                listOfNotNull(
                    ReportLegendItem(stringResource(Res.string.reports_spending), palette.negative),
                    monthlySpendingAverage(data.monthly)?.let { average ->
                        ReportLegendItem(
                            stringResource(Res.string.reports_average, data.money(average.averageMinor)),
                            palette.chartReference,
                            dashed = true,
                        )
                    },
                )
            }

            ReportKind.INCOME_AND_SPENDING -> {
                listOf(
                    ReportLegendItem(stringResource(Res.string.home_month_income), palette.positive),
                    ReportLegendItem(stringResource(Res.string.reports_spending), palette.negative, hatched = true),
                )
            }

            ReportKind.BUDGETED_AND_SPENT -> {
                listOf(
                    ReportLegendItem(stringResource(Res.string.home_month_budgeted), palette.positive),
                    ReportLegendItem(stringResource(Res.string.home_month_spent), palette.negative),
                )
            }

            ReportKind.NET_WORTH -> {
                listOf(ReportLegendItem(stringResource(Res.string.module_net_worth), palette.accent))
            }
        }
    if (items.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            items.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
                ) {
                    Canvas(Modifier.size(width = if (item.dashed) 16.dp else 10.dp, height = 10.dp)) {
                        when {
                            item.hatched -> {
                                drawHatchedRoundRect(item.color, Offset.Zero, size, CornerRadius(TandemShapes.small.toPx() / 2f))
                            }

                            item.dashed -> {
                                drawReferenceLine(item.color, center.y, 0f, size.width)
                            }

                            else -> {
                                drawCircle(item.color)
                            }
                        }
                    }
                    Text(
                        amountAnnotatedString(item.label, data.displaySettings?.currencyFractionDigits ?: 2),
                        style = tabularTextStyle,
                        color = palette.muted,
                        fontSize = TandemTypography.caption,
                    )
                }
            }
        }
    }
}
