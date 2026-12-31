package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.DashboardReportMeta
import app.tandemforactual.data.store.SummaryCurrencies
import app.tandemforactual.data.store.observeRecordChanges
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CardResults
import app.tandemforactual.ui.core.state.produceCardResults
import app.tandemforactual.ui.core.state.rememberWaitingEdits
import kotlinx.coroutines.flow.conflate

/**
 * The budget every card on [pages] reads, with the budget edits waiting to sync, read once for all of them and again
 * whenever its transactions change; null while it loads or when no card is shown.
 */
@Composable
internal fun rememberDashboardBudget(
    budgetId: String,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
    release: ActualRelease,
): State<FormulaBudget?> {
    val waiting = rememberWaitingEdits(budgetId, mobileSession)
    val needed = pages.orEmpty().any { it.cards.isNotEmpty() }
    val read =
        produceState<Pair<String, FormulaBudget>?>(null, budgetId, mobileSession.repository, needed, waiting, release) {
            if (!needed) value = null
            val repository = mobileSession.repository?.takeIf { needed } ?: return@produceState
            repository.observeRecordChanges(budgetId).conflate().collect {
                value = budgetId to repository.readFormulaBudget(budgetId, platformTodayIsoDate(), waiting, release)
            }
        }
    return remember(read, budgetId) { derivedStateOf { read.value.forBudget(budgetId) } }
}

/** What was read for [budgetId], or null while what's held was read for another budget. */
internal fun <T> Pair<String, T>?.forBudget(budgetId: String): T? = this?.takeIf { it.first == budgetId }?.second

/**
 * The dashboard cards [select] picks, each worked out by [compute] from the dashboard's [budget]. Amounts in other
 * currencies go through the counting module's converter.
 */
@Composable
internal fun <M : Any, T> rememberDashboardCards(
    state: AppState,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
    budget: FormulaBudget?,
    select: (BudgetDashboardCard) -> M?,
    compute: (M, FormulaBudget, SummaryCurrencies) -> T,
): State<CardResults<T>> {
    val planning = mobileSession.planning
    val currencyCode = state.budgetCurrencyCode
    val currencies =
        remember(currencyCode, planning.exchangeRates, planning.accountCurrencies) {
            SummaryCurrencies(CountingCurrency(currencyCode, planning.exchangeRates), planning.accountCurrencies)
        }
    val cards =
        pages
            .orEmpty()
            .flatMap { it.cards }
            .mapNotNull { card -> select(card)?.let { card.id to it } }
            .toMap()
    val queries = cards.mapValues { listOf(it.value, currencies, compute) }
    return produceCardResults(budget, queries) { loaded, id -> compute(cards.getValue(id), loaded, currencies) }
}

/** Picks the calendar or Age of Money settings of cards of [type]. */
internal fun reportCardMeta(type: String): (BudgetDashboardCard) -> DashboardReportMeta? =
    { card -> card.report?.takeIf { card.type == type } }

/** The months a card covers, as Actual writes them under the card's name: one month in full, or a range. */
internal fun dashboardMonthsLabel(
    startMonth: String,
    endMonth: String,
): String =
    if (startMonth == endMonth) {
        parseReportMonth(endMonth)?.let { formatMonth(it.year, it.month) } ?: endMonth
    } else {
        reportMonthRangeLabel(startMonth, endMonth)
    }
