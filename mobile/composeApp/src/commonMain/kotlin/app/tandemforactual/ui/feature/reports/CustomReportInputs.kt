@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.ReportBudgets
import app.tandemforactual.data.planning.ReportExtras
import app.tandemforactual.data.planning.SUNDAY
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordMonths
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberWaitingEdits
import app.tandemforactual.ui.core.tags.rememberBudgetTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What custom reports run over: the budget's rows and counting, the server's release and the [extras] they read. */
internal class CustomReportInputs(
    val transactions: List<SearchableBudgetTransaction>,
    val counting: AppCounting,
    val release: ActualRelease,
    val extras: ReportExtras,
)

/** [CustomReportInputs] for the open budget, kept current as it syncs, or null while its rows load. */
@Composable
internal fun rememberCustomReportInputs(
    state: AppState,
    mobileSession: TandemMobileSession,
): CustomReportInputs? {
    val records = rememberBudgetTransactions(state, mobileSession)
    val counting = rememberAppCounting(state, mobileSession)
    val release = ActualRelease.of(mobileSession.serverVersions?.actual)
    val tags by rememberBudgetTags(mobileSession, state.selectedBudgetId)
    val months by produceState(emptyList<BudgetRecordEntity>(), state.selectedBudgetId, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeRecords(state.selectedBudgetId, BUDGET_MONTH_RECORD).collect { value = it }
    }
    val weekStart = state.budgetDisplaySettings?.firstDayOfWeekIdx ?: SUNDAY
    val waiting = rememberWaitingEdits(state.selectedBudgetId, mobileSession)
    val budgets by produceState<WalkedBudgets?>(null, months, waiting) {
        value = WalkedBudgets(months, waiting, withContext(Dispatchers.Default) { reportBudgets(months, waiting) })
    }
    val current = budgets?.takeIf { it.months === months && it.waiting == waiting }?.budgets
    val extras = remember(tags, current, weekStart) { current?.let { ReportExtras(tags, it, weekStart) } }
    return remember(records, counting, release, extras) {
        if (records != null && counting != null && extras != null) CustomReportInputs(records, counting, release, extras) else null
    }
}

/** [budgets] worked out in the background from [months] with the [waiting] edits, so a stale result is never shown. */
private class WalkedBudgets(
    val months: List<BudgetRecordEntity>,
    val waiting: WaitingEdits,
    val budgets: ReportBudgets,
)

/** The budgeted amounts and budget order of the months among [records] still in the budget, with the [waiting] edits. */
internal fun reportBudgets(
    records: List<BudgetRecordEntity>,
    waiting: WaitingEdits,
): ReportBudgets = ReportBudgets.of(waiting.recordMonths(records))
