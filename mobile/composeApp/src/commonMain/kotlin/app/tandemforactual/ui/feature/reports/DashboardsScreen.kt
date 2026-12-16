@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.FormulaCardResult
import app.tandemforactual.data.store.evaluateFormulaCard
import app.tandemforactual.data.store.formulaNumberFormat
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readDashboards
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.FormulaCardSave
import app.tandemforactual.ui.core.session.budget.deleteDashboardCard
import app.tandemforactual.ui.core.session.budget.restoreDashboardCard
import app.tandemforactual.ui.core.session.budget.saveFormulaCard
import app.tandemforactual.ui.core.session.budget.undoFormulaCardSave
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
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
import app.tandemforactual.ui.generated.resources.reports_formula_add
import app.tandemforactual.ui.generated.resources.setup_open
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The dashboards set up in Actual, card by card; charts open the matching report and other cards say where to see them. */
@Composable
internal fun DashboardsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    onOpenReport: (ReportKind) -> Unit,
    onOpenActivity: (List<FlowFilter>, ReportWindow) -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val pages by produceState<List<BudgetDashboardPage>?>(null, budgetId, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeRecords(budgetId, "dashboard-card").collect { value = repository.readDashboards(budgetId) }
    }
    val formulaResults by rememberFormulaResults(budgetId, mobileSession, pages, state.budgetDisplaySettings)
    val sankeyCards by rememberSankeyCards(budgetId, mobileSession, pages)
    val summaryCards by rememberSummaryCards(state, mobileSession, pages)
    var selected by remember(budgetId) { mutableStateOf("") }
    val editor = rememberFormulaCardEditorState(budgetId)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        val loaded = pages ?: return@PageColumn
        val page = loaded.firstOrNull { it.id == selected } ?: loaded.first()
        if (loaded.size > 1) FilterPills(loaded.map { it.id to it.name }, page.id, { selected = it })
        if (page.cards.isEmpty()) {
            EmptyStateCard(stringResource(Res.string.reports_dashboard_empty), stringResource(Res.string.reports_dashboard_empty_detail))
        }
        page.cards.forEach { card ->
            when {
                card.formula != null -> {
                    FormulaCardView(card, formulaResults[card.id], state.budgetDisplaySettings, state.privacyModeEnabled) {
                        editor.openCard(page.id, card)
                    }
                }

                card.sankey != null -> {
                    SankeyCardView(card, sankeyCards[card.id], state.budgetDisplaySettings, state.privacyModeEnabled, onOpenActivity)
                }

                card.summary != null -> {
                    SummaryCardView(card, summaryCards[card.id], state.budgetDisplaySettings, state.privacyModeEnabled)
                }

                else -> {
                    DashboardCardView(card, onOpenReport)
                }
            }
        }
        TandemActionButton(
            stringResource(Res.string.reports_formula_add),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.fillMaxWidth(),
            icon = Lucide.Plus,
            onClick = { editor.openNew(page.id) },
        )
    }
    FormulaCardEditorSheet(editor, rememberFormulaEditorContext(state, mobileSession))
}

/** The editor's link to the session: writes through Actual's change log, with undo offered in the app's notice. */
@Composable
private fun rememberFormulaEditorContext(
    state: AppState,
    mobileSession: TandemMobileSession,
): FormulaEditorContext {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val writes = remember(budgetId, password, mobileSession) { SessionFormulaCardWrites(mobileSession, budgetId, password) }
    return FormulaEditorContext(
        writes = writes,
        loadBudget = { mobileSession.repository?.readFormulaBudget(budgetId, platformTodayIsoDate()) },
        format = formulaNumberFormat(state.budgetDisplaySettings),
        displaySettings = state.budgetDisplaySettings,
        hideAmounts = state.privacyModeEnabled,
        busy = mobileSession.isPerformingBudgetAction,
        readOnly = state.readOnlyMode,
        showUndo = { message, undo -> mobileSession.transactions.showUndoNotice(message, budgetId, undo) },
        feedback = { budgetActionFeedbackMessage(mobileSession) },
    )
}

private class SessionFormulaCardWrites(
    private val mobileSession: TandemMobileSession,
    private val budgetId: String,
    private val password: String?,
) : FormulaCardWrites {
    override suspend fun save(
        pageId: String,
        cardId: String?,
        draft: FormulaCardDraft,
    ): FormulaCardSave? = mobileSession.budgetEdits.saveFormulaCard(budgetId, pageId, cardId, draft, password)

    override suspend fun undoSave(save: FormulaCardSave): Boolean = mobileSession.budgetEdits.undoFormulaCardSave(budgetId, save, password)

    override suspend fun delete(cardId: String): Boolean = mobileSession.budgetEdits.deleteDashboardCard(budgetId, cardId, password)

    override suspend fun restore(cardId: String): Boolean = mobileSession.budgetEdits.restoreDashboardCard(budgetId, cardId, password)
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

/** Each formula card's result, worked out again whenever the budget's transactions change. */
@Composable
private fun rememberFormulaResults(
    budgetId: String,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
    displaySettings: BudgetDisplaySettings?,
): State<Map<String, FormulaCardResult>> =
    produceState(emptyMap(), budgetId, mobileSession.repository, pages, displaySettings) {
        val repository = mobileSession.repository ?: return@produceState
        val cards = pages.orEmpty().flatMap { it.cards }.filter { it.formula != null }
        if (cards.isEmpty()) return@produceState
        val format = formulaNumberFormat(displaySettings)
        repository.observeRecords(budgetId, TRANSACTION_RECORD).collect {
            val budget = repository.readFormulaBudget(budgetId, platformTodayIsoDate())
            value =
                withContext(Dispatchers.Default) {
                    cards.associate { card -> card.id to evaluateFormulaCard(checkNotNull(card.formula), budget, format) }
                }
        }
    }

/** The Tandem report that shows what a dashboard card charts, or null when there isn't one. */
internal fun dashboardReport(type: String): ReportKind? =
    when (type) {
        "net-worth-card" -> ReportKind.NET_WORTH
        "cash-flow-card" -> ReportKind.INCOME_AND_SPENDING
        "spending-card" -> ReportKind.SPENDING_BY_CATEGORY
        "budget-analysis-card" -> ReportKind.BUDGETED_AND_SPENT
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
