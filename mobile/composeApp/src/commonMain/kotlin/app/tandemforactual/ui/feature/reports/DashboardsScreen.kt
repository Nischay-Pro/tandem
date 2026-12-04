@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readDashboards
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_dashboard_empty
import app.tandemforactual.ui.generated.resources.reports_dashboard_empty_detail
import app.tandemforactual.ui.generated.resources.reports_dashboard_no_text
import app.tandemforactual.ui.generated.resources.reports_dashboard_not_drawn
import app.tandemforactual.ui.generated.resources.reports_dashboard_open_as_report
import app.tandemforactual.ui.generated.resources.setup_open
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The dashboards set up in Actual, card by card; charts open the matching report and other cards say where to see them. */
@Composable
internal fun DashboardsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    onOpenReport: (ReportKind) -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val pages by produceState<List<BudgetDashboardPage>?>(null, budgetId, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeRecords(budgetId, "dashboard-card").collect { value = repository.readDashboards(budgetId) }
    }
    var selected by remember(budgetId) { mutableStateOf("") }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        val loaded = pages ?: return@PageColumn
        val page = loaded.firstOrNull { it.id == selected } ?: loaded.first()
        if (loaded.size > 1) FilterPills(loaded.map { it.id to it.name }, page.id, { selected = it })
        if (page.cards.isEmpty()) {
            EmptyStateCard(stringResource(Res.string.reports_dashboard_empty), stringResource(Res.string.reports_dashboard_empty_detail))
        }
        page.cards.forEach { card -> DashboardCardView(card, onOpenReport) }
    }
}

@Composable
private fun DashboardCardView(
    card: BudgetDashboardCard,
    onOpenReport: (ReportKind) -> Unit,
) {
    val report = dashboardReport(card.type)
    SectionCard(
        card.title,
        dashboardCardDetail(card)?.let { stringResource(it) },
        action = report?.let { stringResource(Res.string.setup_open) },
        onClick = report?.let { { onOpenReport(it) } },
    ) {
        card.text?.takeIf { card.type == MARKDOWN_CARD && it.isNotBlank() }?.let { SectionCardBody { NoteText(it) } }
    }
}

/** The Tandem report that shows what a dashboard card charts, or null when there isn't one. */
internal fun dashboardReport(type: String): ReportKind? =
    when (type) {
        "net-worth-card" -> ReportKind.NET_WORTH
        "cash-flow-card" -> ReportKind.INCOME_AND_SPENDING
        "spending-card" -> ReportKind.SPENDING_BY_CATEGORY
        else -> null
    }

/** What sits under a card's title: where to see it, or nothing for a text card that shows its own words. */
internal fun dashboardCardDetail(card: BudgetDashboardCard): StringResource? =
    when {
        card.type == MARKDOWN_CARD -> if (card.text.isNullOrBlank()) Res.string.reports_dashboard_no_text else null
        dashboardReport(card.type) != null -> Res.string.reports_dashboard_open_as_report
        else -> Res.string.reports_dashboard_not_drawn
    }

private const val MARKDOWN_CARD = "markdown-card"
