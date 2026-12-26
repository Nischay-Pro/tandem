package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_selected_amount
import app.tandemforactual.ui.generated.resources.reports_selected_income
import app.tandemforactual.ui.generated.resources.reports_selected_net_worth
import app.tandemforactual.ui.generated.resources.reports_selected_spending
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

internal class ReportChartAccessibility(
    val description: String,
    val selectedDescription: String?,
    val pointCount: Int,
    val position: Int,
    val activationLabel: String? = null,
    val activate: (() -> Unit)? = null,
    val select: (Int) -> Unit,
) {
    val lastPosition = pointCount - 1
}

@Composable
internal fun reportChartAccessibility(
    kind: ReportKind,
    data: ReportDataBundle,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    selection: ReportChartSelection?,
    onSelect: (ReportChartSelection) -> Unit,
): ReportChartAccessibility {
    val pointCount = reportAccessibilityPointCount(kind, categories, monthly, data.netWorth)
    val lastPosition = pointCount - 1
    val position =
        (selection?.let { reportAccessibilityPosition(kind, it) } ?: lastPosition)
            .coerceIn(0, lastPosition.coerceAtLeast(0))
    return ReportChartAccessibility(
        description = reportChartDescription(kind, data),
        selectedDescription = reportSelectedAccessibilityDescription(kind, position, categories, monthly, data),
        pointCount = pointCount,
        position = position,
        activate = reportAccessibilitySelection(kind, position, categories, monthly, data.netWorth)?.let { chosen -> { onSelect(chosen) } },
    ) { next ->
        reportAccessibilitySelection(kind, next, categories, monthly, data.netWorth)?.let(onSelect)
    }
}

internal fun Modifier.reportAccessibilitySemantics(accessibility: ReportChartAccessibility): Modifier =
    semantics {
        contentDescription = accessibility.description
        accessibility.selectedDescription?.let { stateDescription = it }
        accessibility.activate?.let { activate ->
            onClick(label = accessibility.activationLabel) {
                activate()
                true
            }
            accessibility.activationLabel?.let { label ->
                customActions =
                    listOf(
                        CustomAccessibilityAction(label) {
                            activate()
                            true
                        },
                    )
            }
        }
        if (accessibility.pointCount > 1) {
            progressBarRangeInfo =
                ProgressBarRangeInfo(
                    current = accessibility.position.toFloat(),
                    range = 0f..accessibility.lastPosition.toFloat(),
                    steps = accessibility.pointCount - 2,
                )
            setProgress { value ->
                accessibility.select(value.roundToInt().coerceIn(0, accessibility.lastPosition))
                true
            }
        }
    }

@Composable
internal fun Modifier.reportAccessibilityKeyboard(accessibility: ReportChartAccessibility): Modifier {
    var focused by remember { mutableStateOf(false) }
    val outline = tandemPalette.outline
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown || accessibility.pointCount == 0) {
            false
        } else {
            val next =
                when (event.key) {
                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                        accessibility.activate?.invoke() ?: return@onKeyEvent false
                        return@onKeyEvent true
                    }

                    Key.DirectionLeft, Key.DirectionDown -> {
                        accessibility.position - 1
                    }

                    Key.DirectionRight, Key.DirectionUp -> {
                        accessibility.position + 1
                    }

                    else -> {
                        return@onKeyEvent false
                    }
                }
            accessibility.select(next.coerceIn(0, accessibility.lastPosition))
            true
        }
    }.then(
        if (accessibility.pointCount > 0) {
            Modifier
                .onFocusChanged { focused = it.isFocused }
                .border(FOCUS_RING, if (focused) outline else Color.Transparent)
                .focusable()
        } else {
            Modifier
        },
    )
}

private val FOCUS_RING = 2.dp

private fun reportAccessibilityPointCount(
    kind: ReportKind,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
): Int =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> categories.size
        ReportKind.SPENDING_OVER_TIME -> monthly.size
        ReportKind.INCOME_AND_SPENDING -> monthly.size * 2
        ReportKind.NET_WORTH -> netWorth.size
        ReportKind.BUDGETED_AND_SPENT -> 0
    }

@Composable
private fun reportSelectedAccessibilityDescription(
    kind: ReportKind,
    position: Int,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    data: ReportDataBundle,
): String? {
    val selection = reportAccessibilitySelection(kind, position, categories, monthly, data.netWorth)
    return selection?.let { reportAccessibilityPointDescription(kind, it, categories, monthly, data) }
}

private fun reportAccessibilitySelection(
    kind: ReportKind,
    position: Int,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
): ReportChartSelection? {
    if (position !in 0 until reportAccessibilityPointCount(kind, categories, monthly, netWorth)) return null
    return when (kind) {
        ReportKind.SPENDING_BY_CATEGORY, ReportKind.SPENDING_OVER_TIME, ReportKind.NET_WORTH -> ReportChartSelection(position)
        ReportKind.INCOME_AND_SPENDING -> ReportChartSelection(position / 2, income = position % 2 == 0)
        ReportKind.BUDGETED_AND_SPENT -> null
    }
}

private fun reportAccessibilityPosition(
    kind: ReportKind,
    selection: ReportChartSelection,
): Int =
    when (kind) {
        ReportKind.INCOME_AND_SPENDING -> selection.index * 2 + if (selection.income) 0 else 1
        else -> selection.index
    }

@Composable
private fun reportAccessibilityPointDescription(
    kind: ReportKind,
    selection: ReportChartSelection,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    data: ReportDataBundle,
): String? =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            categories.getOrNull(selection.index)?.let {
                stringResource(Res.string.reports_selected_amount, it.category, data.money(it.spendingMinor))
            }
        }

        ReportKind.SPENDING_OVER_TIME -> {
            monthly.getOrNull(selection.index)?.let {
                stringResource(Res.string.reports_selected_amount, it.month, data.money(it.spendingMinor))
            }
        }

        ReportKind.INCOME_AND_SPENDING -> {
            monthly.getOrNull(selection.index)?.let { point ->
                if (selection.income) {
                    stringResource(Res.string.reports_selected_income, point.month, data.money(point.incomeMinor))
                } else {
                    stringResource(Res.string.reports_selected_spending, point.month, data.money(point.spendingMinor))
                }
            }
        }

        ReportKind.NET_WORTH -> {
            data.netWorth.getOrNull(selection.index)?.let { point ->
                val assets = point.allAccountsAssetsMinor
                val debts = point.allAccountsDebtsMinor
                stringResource(
                    Res.string.reports_selected_net_worth,
                    point.month,
                    data.money(assets - debts),
                    data.money(assets),
                    data.money(debts),
                )
            }
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            null
        }
    }
