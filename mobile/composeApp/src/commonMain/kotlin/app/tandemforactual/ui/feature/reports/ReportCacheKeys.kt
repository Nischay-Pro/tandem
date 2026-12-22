package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.accountRecordsWithQueuedEdits
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.countingSetup
import app.tandemforactual.ui.core.state.pendingCategoryDeletesFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * What decides how reports count: the What counts choices, each account's class, queued renames included, and the
 * queued category deletes.
 */
internal data class ReportCountingKey(
    val options: CountingOptions,
    val accountClasses: Map<String, AccountClass>,
    val deletes: PendingCategoryDeletes = PendingCategoryDeletes(),
)

/** The key of the counting these figures are worked out from, so they are cached only under the state that made them. */
internal fun AppCounting.reportCountingKey(): ReportCountingKey =
    ReportCountingKey(
        options,
        book.accounts.mapValues {
            it.value.accountClass
        },
        deletes,
    )

/** The open budget's [ReportCountingKey], from its planning choices and its accounts with queued edits applied. */
internal fun TandemMobileSession.reportCountingKey(budgetId: String): ReportCountingKey {
    val setup = planning.countingSetup()
    return ReportCountingKey(
        setup.options,
        setup.accountClasses(budgetQueue.accountRecordsWithQueuedEdits(budgetId, accountRecords)),
        pendingCategoryDeletesFor(budgetId),
    )
}

/** [reportCountingKey] for the open budget, worked out again only when its choices, kinds, accounts or queued edits change. */
@Composable
internal fun rememberPlanningCountingKey(
    mobileSession: TandemMobileSession,
    budgetId: String,
): ReportCountingKey =
    remember(mobileSession, budgetId) {
        derivedStateOf(structuralEqualityPolicy()) { mobileSession.reportCountingKey(budgetId) }
    }.value

/** The cache slot for one budget's reports over [window] under [counting], so a changed choice or account kind never shows old figures. */
internal fun reportsCacheKey(
    budgetId: String,
    window: ReportWindow,
    netWorthWindow: ReportWindow,
    categoryNames: Map<String, String>,
    attempt: Int,
    counting: ReportCountingKey,
): String =
    "$budgetId|${window.startDate}|${window.throughDate}|${window.allDates}|${netWorthWindow.monthIds}|" +
        listOf(categoryNames, attempt, counting).joinToString("|") { it.hashCode().toString() }

/** A report's result with the cache [key] of the inputs it was worked out from. */
internal class Keyed<T>(
    val key: String,
    val result: Result<T>,
)

internal fun <T> Flow<Result<T>>.keyedBy(key: String): Flow<Keyed<T>> = map { Keyed(key, it) }
