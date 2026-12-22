@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowSort
import app.tandemforactual.data.flow.SankeyCard
import app.tandemforactual.data.flow.SankeyMode
import app.tandemforactual.data.flow.foldThinNodes
import app.tandemforactual.data.flow.sankeyCard
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.THIN_NODE_SHARE
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.rememberPendingCategoryDeletes
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.money_flow_card_budgeted
import app.tandemforactual.ui.generated.resources.money_flow_card_spent
import app.tandemforactual.ui.generated.resources.money_flow_card_transfers_left_out
import app.tandemforactual.ui.generated.resources.money_flow_card_unsupported
import app.tandemforactual.ui.generated.resources.reports_no_period_data
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A Sankey card from Actual's dashboards, drawn with the same chart as Money flow and the card's own settings. */
@Composable
internal fun SankeyCardView(
    card: BudgetDashboardCard,
    result: SankeyCard?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
    onOpenActivity: (List<FlowFilter>, ReportWindow) -> Unit,
) {
    SectionCard(card.title, result?.let { sankeyCardDetail(it) }) {
        SectionCardBody {
            val flow = result?.flow
            when {
                result == null -> {
                    ReportChartSkeleton(CARD_CHART_HEIGHT)
                }

                flow == null -> {
                    NoteText(stringResource(Res.string.money_flow_card_unsupported))
                }

                flow.links.isEmpty() && result.transfersLeftOut -> {
                    InlineMessage(stringResource(Res.string.money_flow_card_transfers_left_out), InlineMessageKind.INFO)
                }

                flow.links.isEmpty() -> {
                    NoteText(stringResource(Res.string.reports_no_period_data))
                }

                else -> {
                    val format = MoneyFlowFormat(displaySettings, hideAmounts, result.meta.showPercentages)
                    val perGroup = result.meta.sort != FlowSort.GLOBAL
                    val shown = remember(flow, perGroup) { foldThinNodes(flow, THIN_NODE_SHARE, perGroup) }
                    val words = moneyFlowWords(shown, format)
                    var selection by remember(shown) { mutableStateOf<FlowHit?>(null) }
                    val window = sankeyCardWindow(result)
                    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                        if (result.transfersLeftOut) {
                            InlineMessage(stringResource(Res.string.money_flow_card_transfers_left_out), InlineMessageKind.INFO)
                        }
                        MoneyFlowChart(shown, words, selection, { selection = it }, CARD_CHART_HEIGHT)
                        MoneyFlowSelection(shown, words, selection, format, { filters -> onOpenActivity(filters, window) })
                    }
                }
            }
        }
    }
}

/** The months a card covers and whether it shows spending or budgeting, as the card's subtitle in Actual reads. */
@Composable
private fun sankeyCardDetail(card: SankeyCard): String {
    val months =
        if (card.startMonth ==
            card.endMonth
        ) {
            reportMonthLabelShort(card.endMonth)
        } else {
            reportMonthRangeLabel(card.startMonth, card.endMonth)
        }
    return stringResource(
        if (card.meta.mode ==
            SankeyMode.BUDGETED
        ) {
            Res.string.money_flow_card_budgeted
        } else {
            Res.string.money_flow_card_spent
        },
        months,
    )
}

/** The dates a card's transactions come from, for opening them in Activity. */
internal fun sankeyCardWindow(card: SankeyCard): ReportWindow {
    val first = card.fromDate.take(MONTH_LENGTH)
    val last = card.throughDate.take(MONTH_LENGTH)
    return ReportWindow(card.fromDate, card.throughDate, first, last, reportMonthsBetween(first, last), exactDays = true)
}

/** Every Sankey card on the dashboards worked out from this device's budget, again whenever its transactions change. */
@Composable
internal fun rememberSankeyCards(
    budgetId: String,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
): State<Map<String, SankeyCard>> {
    val release = ActualRelease.of(mobileSession.serverVersions?.actual)
    val deletes = rememberPendingCategoryDeletes(budgetId, mobileSession)
    return produceState(emptyMap(), budgetId, mobileSession.repository, pages, release, deletes) {
        val repository = mobileSession.repository ?: return@produceState
        val cards = pages.orEmpty().flatMap { it.cards }.filter { it.sankey != null }
        if (cards.isEmpty()) return@produceState
        repository.observeRecords(budgetId, TRANSACTION_RECORD).collect {
            val budget = repository.readFormulaBudget(budgetId, platformTodayIsoDate(), deletes)
            value =
                withContext(Dispatchers.Default) {
                    cards.associate { card -> card.id to sankeyCard(checkNotNull(card.sankey), budget, CARD_MAX_NODES, release) }
                }
        }
    }
}

private val CARD_CHART_HEIGHT = 280.dp
private const val CARD_MAX_NODES = 8
