package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.DashboardReportMeta
import app.tandemforactual.data.store.SummaryCurrencies
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readFormulaBudget
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.rememberPendingCategoryDeletes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The dashboard cards [select] picks, each worked out by [compute] from this device's budget, again whenever its
 * transactions change. Amounts in other currencies go through the counting module's converter.
 */
@Composable
internal fun <M : Any, T> rememberDashboardCards(
    state: AppState,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
    select: (BudgetDashboardCard) -> M?,
    compute: (M, FormulaBudget, SummaryCurrencies) -> T,
): State<Map<String, T>> {
    val budgetId = state.selectedBudgetId
    val planning = mobileSession.planning
    val currencyCode = state.budgetCurrencyCode
    val currencies =
        remember(currencyCode, planning.exchangeRates, planning.accountCurrencies) {
            SummaryCurrencies(CountingCurrency(currencyCode, planning.exchangeRates), planning.accountCurrencies)
        }
    val deletes = rememberPendingCategoryDeletes(budgetId, mobileSession)
    return produceState(emptyMap(), budgetId, mobileSession.repository, pages, currencies, compute, deletes) {
        val repository = mobileSession.repository ?: return@produceState
        val cards = pages.orEmpty().flatMap { it.cards }.mapNotNull { card -> select(card)?.let { card.id to it } }
        if (cards.isEmpty()) return@produceState
        repository.observeRecords(budgetId, TRANSACTION_RECORD).collect {
            val budget = repository.readFormulaBudget(budgetId, platformTodayIsoDate(), deletes)
            value = withContext(Dispatchers.Default) { cards.associate { (id, meta) -> id to compute(meta, budget, currencies) } }
        }
    }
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
