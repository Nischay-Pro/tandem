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
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.flow.FlowFilter
import app.tandemforactual.data.flow.SankeyCard
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.AGE_OF_MONEY_CARD
import app.tandemforactual.data.store.AgeOfMoneyCardData
import app.tandemforactual.data.store.BalanceForecastCardData
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.CALENDAR_CARD
import app.tandemforactual.data.store.CUSTOM_REPORT_CARD
import app.tandemforactual.data.store.CalendarCard
import app.tandemforactual.data.store.CrossoverCardData
import app.tandemforactual.data.store.ExperimentalCardFeature
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.FormulaCardResult
import app.tandemforactual.data.store.MonteCarloCardData
import app.tandemforactual.data.store.MonteCarloCards
import app.tandemforactual.data.store.SummaryCard
import app.tandemforactual.data.store.ageOfMoneyCard
import app.tandemforactual.data.store.calendarCard
import app.tandemforactual.data.store.crossoverCard
import app.tandemforactual.data.store.evaluateFormulaCard
import app.tandemforactual.data.store.formulaNumberFormat
import app.tandemforactual.data.store.hiddenExperimentalCard
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readDashboards
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.BudgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.FormulaCardSave
import app.tandemforactual.ui.core.session.budget.deleteDashboardCard
import app.tandemforactual.ui.core.session.budget.restoreDashboardCard
import app.tandemforactual.ui.core.session.budget.saveFormulaCard
import app.tandemforactual.ui.core.session.budget.undoFormulaCardSave
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.session.rememberBudgetRelease
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CardResults
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.produceCardResults
import app.tandemforactual.ui.core.state.waitingEditsFor
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.CardErrorState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.report_load_failed
import app.tandemforactual.ui.generated.resources.reports_dashboard_custom_report
import app.tandemforactual.ui.generated.resources.reports_dashboard_empty
import app.tandemforactual.ui.generated.resources.reports_dashboard_empty_detail
import app.tandemforactual.ui.generated.resources.reports_dashboard_empty_in_actual
import app.tandemforactual.ui.generated.resources.reports_dashboard_no_text
import app.tandemforactual.ui.generated.resources.reports_dashboard_not_drawn
import app.tandemforactual.ui.generated.resources.reports_dashboard_open_as_report
import app.tandemforactual.ui.generated.resources.reports_formula_add
import app.tandemforactual.ui.generated.resources.setup_open
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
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
    val settings = state.budgetDisplaySettings
    val release = rememberBudgetRelease(mobileSession, budgetId)
    val shown = remember(pages, settings?.enabledFlags, release) { pages?.withoutHiddenCards(settings, release) }
    val budget by rememberDashboardBudget(budgetId, mobileSession, shown, release)
    val formulaResults by rememberFormulaResults(shown, settings, budget)
    val sankeyCards by rememberSankeyCards(release, shown, budget)
    val summaryCards by rememberSummaryCards(state, mobileSession, shown, budget)
    val calendarCards by rememberDashboardCards(state, mobileSession, shown, budget, reportCardMeta(CALENDAR_CARD), ::calendarCard)
    val ageCards by rememberDashboardCards(state, mobileSession, shown, budget, reportCardMeta(AGE_OF_MONEY_CARD), ::ageOfMoneyCard)
    val crossoverCards by rememberDashboardCards(state, mobileSession, shown, budget, { it.crossover }, ::crossoverCard)
    val monteCarlo = remember(budgetId, release) { MonteCarloCards(release) }
    val monteCarloCards by rememberDashboardCards(state, mobileSession, shown, budget, { it.monteCarlo }, monteCarlo::card)
    var selected by remember(budgetId) { mutableStateOf("") }
    val editor = rememberFormulaCardEditorState(budgetId)
    val forecastCards by rememberForecastCards(state, mobileSession, shown, budget, release)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        val loaded = pages ?: return@PageColumn
        val page = loaded.firstOrNull { it.id == selected } ?: loaded.first()
        if (loaded.size > 1) WrappingFilterPills(loaded.map { it.id to it.name }, page.id, { selected = it })
        val formulaCards = ExperimentalCardFeature.FORMULA.isOn(settings)
        if (page.cards.isEmpty()) {
            val detail = if (formulaCards) Res.string.reports_dashboard_empty_detail else Res.string.reports_dashboard_empty_in_actual
            EmptyStateCard(stringResource(Res.string.reports_dashboard_empty), stringResource(detail))
        }
        val cards =
            DashboardCards(
                formulaResults.values,
                sankeyCards.values,
                summaryCards.values,
                calendarCards.values,
                ageCards.values,
                crossoverCards.values,
                monteCarloCards.values,
                forecastCards.values,
                listOf(formulaResults, sankeyCards, summaryCards, calendarCards, ageCards, crossoverCards, monteCarloCards, forecastCards)
                    .fold(emptyMap()) { failures, results -> failures + results.failures() },
            ) { editor.openCard(page.id, it) }
        page.cards.forEach { card -> DashboardCardSlot(card, cards, state, release, onOpenReport, onOpenActivity) }
        if (!formulaCards) return@PageColumn
        TandemActionButton(
            stringResource(Res.string.reports_formula_add),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.fillMaxWidth(),
            icon = Lucide.Plus,
            onClick = { editor.openNew(page.id) },
        )
    }
    FormulaCardEditorSheet(editor, rememberFormulaEditorContext(state, mobileSession, release))
}

/** The pages without the cards Actual leaves empty while their experimental feature is off, so those aren't worked out. */
private fun List<BudgetDashboardPage>.withoutHiddenCards(
    settings: BudgetDisplaySettings?,
    release: ActualRelease,
) = map { page -> page.copy(cards = page.cards.filter { hiddenExperimentalCard(it.type, settings, release) == null }) }

/** The editor's link to the session: writes through Actual's change log, with undo offered in the app's notice. */
@Composable
private fun rememberFormulaEditorContext(
    state: AppState,
    mobileSession: TandemMobileSession,
    release: ActualRelease,
): FormulaEditorContext {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val writes = remember(budgetId, password, mobileSession) { SessionFormulaCardWrites(mobileSession, budgetId, password) }
    return FormulaEditorContext(
        writes = writes,
        loadBudget = {
            mobileSession.repository?.readFormulaBudget(
                budgetId,
                platformTodayIsoDate(),
                mobileSession.waitingEditsFor(budgetId),
                release,
            )
        },
        format = formulaNumberFormat(state.budgetDisplaySettings),
        displaySettings = state.budgetDisplaySettings,
        hideAmounts = state.privacyModeEnabled,
        busy = mobileSession.isPerformingBudgetAction,
        readOnly = state.readOnlyMode,
        showUndo = { message, undo -> mobileSession.transactions.showUndoNotice(message, budgetId, undo) },
        feedback = { BudgetActionFeedbackMessage(mobileSession) },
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

    override suspend fun finishing(
        failure: StringResource,
        write: suspend () -> Boolean,
    ) {
        mobileSession.finishingEdit(budgetId, failure) { write() }
    }
}

/** Every worked-out card on the dashboards by card id, and how to open a formula card's editor. */
private class DashboardCards(
    val formulas: Map<String, FormulaCardResult>,
    val sankeys: Map<String, SankeyCard>,
    val summaries: Map<String, SummaryCard>,
    val calendars: Map<String, CalendarCard>,
    val ages: Map<String, AgeOfMoneyCardData>,
    val crossovers: Map<String, CrossoverCardData>,
    val monteCarlos: Map<String, MonteCarloCardData>,
    val forecasts: Map<String, BalanceForecastCardData>,
    val failures: Map<String, () -> Unit>,
    val editFormula: (BudgetDashboardCard) -> Unit,
)

@Composable
private fun DashboardCardSlot(
    card: BudgetDashboardCard,
    results: DashboardCards,
    state: AppState,
    release: ActualRelease,
    onOpenReport: (ReportKind) -> Unit,
    onOpenActivity: (List<FlowFilter>, ReportWindow) -> Unit,
) {
    val settings = state.budgetDisplaySettings
    val hideAmounts = state.privacyModeEnabled
    val hidden = hiddenExperimentalCard(card.type, settings, release)
    when {
        hidden != null -> ExperimentalCardNotice(card.title, hidden)
        card.id in results.failures -> DashboardCardFailed(card.title, results.failures.getValue(card.id))
        card.formula != null -> FormulaCardView(card, results.formulas[card.id], settings, hideAmounts) { results.editFormula(card) }
        card.sankey != null -> SankeyCardView(card, results.sankeys[card.id], settings, hideAmounts, onOpenActivity)
        card.summary != null -> SummaryCardView(card, results.summaries[card.id], settings, hideAmounts)
        card.type == CALENDAR_CARD -> CalendarCardView(card, results.calendars[card.id], settings, hideAmounts)
        card.type == AGE_OF_MONEY_CARD -> DashboardAgeOfMoneyView(card, results.ages[card.id], hideAmounts)
        card.crossover != null -> CrossoverCardView(card, results.crossovers[card.id], settings, hideAmounts)
        card.monteCarlo != null -> MonteCarloCardView(card, results.monteCarlos[card.id], settings, hideAmounts)
        card.balanceForecast != null -> BalanceForecastCardView(card, results.forecasts[card.id], settings, hideAmounts)
        else -> DashboardCardView(card, onOpenReport)
    }
}

@Composable
private fun DashboardCardFailed(
    title: String,
    onRetry: () -> Unit,
) {
    SectionCard(title, null) { CardErrorState(stringResource(Res.string.report_load_failed), onRetry) }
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
        if (card.type == CUSTOM_REPORT_CARD) {
            SectionCardBody { InlineMessage(stringResource(Res.string.reports_dashboard_custom_report), InlineMessageKind.INFO) }
        }
    }
}

/** Each formula card's result, worked out from the dashboard's [budget]. */
@Composable
private fun rememberFormulaResults(
    pages: List<BudgetDashboardPage>?,
    displaySettings: BudgetDisplaySettings?,
    budget: FormulaBudget?,
): State<CardResults<FormulaCardResult>> =
    produceCardResults(budget, formulaQueries(pages, displaySettings)) { loaded, id ->
        val format = formulaNumberFormat(displaySettings)
        val card = pages.orEmpty().flatMap { it.cards }.first { it.id == id }
        evaluateFormulaCard(checkNotNull(card.formula), loaded, format)
    }

private fun formulaQueries(
    pages: List<BudgetDashboardPage>?,
    displaySettings: BudgetDisplaySettings?,
): Map<String, Any?> =
    pages
        .orEmpty()
        .flatMap { it.cards }
        .filter { it.formula != null }
        .associate { it.id to listOf(it.formula, displaySettings) }

/** The Tandem report that shows what a dashboard card charts, or null when there isn't one. */
internal fun dashboardReport(type: String): ReportKind? =
    when (type) {
        "net-worth-card" -> ReportKind.NET_WORTH
        "cash-flow-card" -> ReportKind.INCOME_AND_SPENDING
        "spending-card" -> ReportKind.SPENDING_BY_CATEGORY
        "budget-analysis-card" -> ReportKind.BUDGETED_AND_SPENT
        else -> null
    }

/** What sits under a card's title: where to see it, or nothing for a text or custom report card that explains itself. */
internal fun dashboardCardDetail(card: BudgetDashboardCard): StringResource? =
    when {
        card.type == MARKDOWN_CARD -> if (card.text.isNullOrBlank()) Res.string.reports_dashboard_no_text else null
        card.type == CUSTOM_REPORT_CARD -> null
        dashboardReport(card.type) != null -> Res.string.reports_dashboard_open_as_report
        else -> Res.string.reports_dashboard_not_drawn
    }

private const val MARKDOWN_CARD = "markdown-card"
