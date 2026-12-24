@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.CashFlowSource
import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowFilterField
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowNodeKind
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.foldThinNodes
import app.tandemforactual.data.store.countingSources
import app.tandemforactual.ui.core.THIN_NODE_SHARE
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberWaitingDeletes
import app.tandemforactual.ui.core.ui.CountingNotes
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.SideBySideOrStacked
import app.tandemforactual.ui.design.templates.PageDashboardLazyColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_a_budget
import app.tandemforactual.ui.generated.resources.money_flow_node_income
import app.tandemforactual.ui.generated.resources.money_flow_node_overspent
import app.tandemforactual.ui.generated.resources.money_flow_node_saved
import app.tandemforactual.ui.generated.resources.money_flow_source_categories
import app.tandemforactual.ui.generated.resources.money_flow_source_payees
import app.tandemforactual.ui.generated.resources.money_flow_spent
import app.tandemforactual.ui.generated.resources.report_load_failed
import app.tandemforactual.ui.generated.resources.report_view_transactions
import app.tandemforactual.ui.generated.resources.reports_choose_budget
import app.tandemforactual.ui.generated.resources.reports_choose_budget_detail
import app.tandemforactual.ui.generated.resources.reports_choose_period
import app.tandemforactual.ui.generated.resources.reports_choose_period_detail
import app.tandemforactual.ui.generated.resources.reports_no_data
import app.tandemforactual.ui.generated.resources.reports_no_data_detail
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.jetbrains.compose.resources.stringResource

/**
 * Money flow: income from each payee or income category flowing into one Income node, which splits into category
 * groups and their categories, with what's left as Saved or the shortfall as Overspent. Uses the reports' period.
 */
@Composable
internal fun MoneyFlowScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    onOpenActivity: (List<FlowFilter>, ReportWindow) -> Unit,
    onChooseBudget: () -> Unit,
) {
    val periodMode = ReportPeriodMode.entries.firstOrNull { it.name == state.reportsPeriodMode } ?: ReportPeriodMode.MONTH
    val rangePreset = ReportRangePreset.entries.firstOrNull { it.name == state.reportsRangePreset } ?: ReportRangePreset.LAST_6_MONTHS
    val today = platformTodayIsoDate()
    val window =
        createReportWindow(
            state.reportsMonthId,
            periodMode,
            rangePreset,
            today,
            mobileSession.budgetMonthIds,
            state.monthStart.monthOf(today),
        )
    if (state.selectedBudgetId.isBlank() || window == null) {
        Column(Modifier.fillMaxSize().padding(TandemSpacing.screen)) {
            if (state.selectedBudgetId.isBlank()) {
                EmptyStateCard(
                    stringResource(Res.string.accounts_choose_a_budget),
                    stringResource(Res.string.reports_choose_budget_detail),
                    actionLabel = stringResource(Res.string.reports_choose_budget),
                    onAction = onChooseBudget,
                )
            } else {
                EmptyStateCard(stringResource(Res.string.reports_choose_period), stringResource(Res.string.reports_choose_period_detail))
            }
        }
        return
    }
    var source by rememberSaveable { mutableStateOf(CashFlowSource.PAYEES) }
    PageDashboardLazyColumn(verticalSpacing = TandemSpacing.medium) {
        item(key = "money-flow-period") { ReportsPeriodItem(state, mobileSession.budgetMonthIds, periodMode, rangePreset) }
        item(key = "money-flow-chart") {
            MoneyFlowCard(state, mobileSession, window, source, { source = it }) { filters -> onOpenActivity(filters, window) }
        }
    }
}

@Composable
private fun MoneyFlowCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    window: ReportWindow,
    source: CashFlowSource,
    onSource: (CashFlowSource) -> Unit,
    onOpen: (List<FlowFilter>) -> Unit,
) {
    SurfaceCard {
        BoxWithConstraints(Modifier.padding(TandemSpacing.large)) {
            val maxNodes = if (maxWidth < WIDE_CARD) PHONE_NODES else TABLET_NODES
            var attempt by remember { mutableIntStateOf(0) }
            val load by rememberCashFlow(state, mobileSession, CashFlowQuery(window, platformTodayIsoDate(), source, maxNodes), attempt)
            val format = MoneyFlowFormat(state.budgetDisplaySettings, state.privacyModeEnabled, showPercentages = false)
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                WrappingFilterPills(
                    listOf(
                        CashFlowSource.PAYEES to stringResource(Res.string.money_flow_source_payees),
                        CashFlowSource.INCOME_CATEGORIES to stringResource(Res.string.money_flow_source_categories),
                    ),
                    source,
                    onSource,
                )
                LoadingContent(
                    load,
                    loading = { ReportChartSkeleton(CHART_HEIGHT) },
                    empty = { EmptyState(stringResource(Res.string.reports_no_data), stringResource(Res.string.reports_no_data_detail)) },
                    error = { ErrorState(stringResource(Res.string.report_load_failed), { attempt += 1 }) },
                ) { counted ->
                    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                        MoneyFlowContent(counted.flow, format, onOpen)
                        CountingNotes(state, null, counted.unconverted)
                    }
                }
            }
        }
    }
}

/** The period's flow from the shared counting of this device's transactions, worked out again whenever it changes. */
@Composable
private fun rememberCashFlow(
    state: AppState,
    mobileSession: TandemMobileSession,
    query: CashFlowQuery,
    attempt: Int,
): State<LoadState<CountedCashFlow>> {
    val counting = rememberAppCounting(state, mobileSession)
    val waiting = rememberWaitingDeletes(state.selectedBudgetId, mobileSession)
    val sources =
        remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords, mobileSession.payeeRecords, waiting) {
            countingSources(mobileSession.categoryRecords, mobileSession.categoryGroupRecords, mobileSession.payeeRecords, emptyList())
                .withoutWaitingDeletes(waiting)
        }
    return produceState<LoadState<CountedCashFlow>>(LoadState.Loading, counting, sources, query, attempt) {
        val shared = counting ?: return@produceState
        flow { emit(LoadState.of(countedCashFlow(shared, sources, query)) { it.flow.links.isEmpty() }) }
            .flowOn(Dispatchers.Default)
            .catch { emit(LoadState.Error(it)) }
            .collect { value = it }
    }
}

@Composable
private fun MoneyFlowContent(
    flow: MoneyFlow,
    format: MoneyFlowFormat,
    onOpen: (List<FlowFilter>) -> Unit,
) {
    val shown = remember(flow) { foldThinNodes(flow, THIN_NODE_SHARE, perGroup = true) }
    var selection by remember(shown) { mutableStateOf<FlowHit?>(null) }
    val words = moneyFlowWords(shown, format)
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        MoneyFlowTotals(flow, format, onOpen)
        MoneyFlowChart(shown, words, selection, { selection = it }, CHART_HEIGHT)
        MoneyFlowSelection(shown, words, selection, format, onOpen)
    }
}

/** Income, spending, and what was saved or overspent over the period, above the chart; income and spending open their transactions. */
@Composable
internal fun MoneyFlowTotals(
    flow: MoneyFlow,
    format: MoneyFlowFormat,
    onOpen: (List<FlowFilter>) -> Unit,
) {
    val hub = flow.nodes.firstOrNull { it.kind == FlowNodeKind.INCOME }?.id
    val overspent = flow.links.filter { flow.node(it.from)?.kind == FlowNodeKind.OVERSPENT }.sumOf { it.amount }
    val saved = flow.links.filter { flow.node(it.to)?.kind == FlowNodeKind.SAVED }.sumOf { it.amount }
    val income = flow.links.filter { it.to == hub }.sumOf { it.amount } - overspent
    val spent = flow.links.filter { it.from == hub }.sumOf { it.amount } - saved
    val palette = tandemPalette
    val short = overspent > 0L
    val incomeLabel = stringResource(Res.string.money_flow_node_income)
    val spentLabel = stringResource(Res.string.money_flow_spent)
    val savedLabel = stringResource(if (short) Res.string.money_flow_node_overspent else Res.string.money_flow_node_saved)
    SideBySideOrStacked(
        listOf(
            { box ->
                MoneyFlowTotal(incomeLabel, income, format, palette.text, box) {
                    onOpen(listOf(FlowFilter(FlowFilterField.INCOME, emptyList(), "")))
                }
            },
            { box ->
                MoneyFlowTotal(spentLabel, spent, format, palette.text, box) {
                    onOpen(listOf(FlowFilter(FlowFilterField.SPENDING, emptyList(), "")))
                }
            },
            { box ->
                MoneyFlowTotal(
                    savedLabel,
                    if (short) overspent else saved,
                    format,
                    if (short) palette.negative else palette.positive,
                    box,
                    null,
                )
            },
        ),
    )
}

@Composable
private fun MoneyFlowTotal(
    label: String,
    amount: Long,
    format: MoneyFlowFormat,
    color: Color,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    val open =
        if (onClick == null) {
            Modifier
        } else {
            Modifier
                .clip(RoundedCornerShape(TandemShapes.small))
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.report_view_transactions), onClick = onClick)
        }
    Column(
        modifier.heightIn(min = MIN_TOUCH_TARGET).then(open).padding(TandemSpacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(label, color = tandemPalette.muted, fontSize = TandemTypography.label, modifier = Modifier.weight(1f, fill = false))
            if (onClick != null) {
                Icon(
                    Lucide.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.small),
                    tint = tandemPalette.accent,
                )
            }
        }
        PrivacyAmountText(format.money(amount), format.hideAmounts, color = color, fontSize = TandemTypography.periodTitle)
    }
}

private val CHART_HEIGHT = 320.dp
private val WIDE_CARD = 600.dp
private const val PHONE_NODES = 8
private const val TABLET_NODES = 12
