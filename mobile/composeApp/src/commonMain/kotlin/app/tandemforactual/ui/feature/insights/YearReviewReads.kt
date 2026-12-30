@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.store.budgetedByMonth
import app.tandemforactual.data.store.scheduledTransactionIds
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.design.feedback.LoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

/** What a year's figures need from the database besides what counting holds. */
internal data class YearReviewReads(
    /** The transactions a schedule accounts for. */
    val scheduledIds: Set<String>,
    val budgetedByMonth: Map<Int, Long>,
)

/** A year's figures as far as they are loaded, and the way to retry after a failure. */
internal class YearReviewLoad(
    val report: LoadState<YearReviewFigures>,
    val retry: () -> Unit,
)

private class YearReviewInputs(
    val counting: AppCounting,
    val today: String,
    val names: RecordNames,
    val cardIds: Set<String>,
    val reads: YearReviewReads,
    val hidden: Set<String>,
) {
    fun figures(year: Int): YearReviewFigures =
        counting.yearReviewFigures(year, today, names, cardIds, reads.scheduledIds, reads.budgetedByMonth, hidden)
}

/** [year]'s figures. Only the reader's choices start over: newer data replaces the figures without dropping to the cover. */
@Composable
internal fun rememberYearReviewLoad(
    budgetId: String,
    mobileSession: TandemMobileSession,
    counting: AppCounting?,
    names: RecordNames,
    cardIds: Set<String>,
    today: String,
    year: Int,
    reader: (suspend () -> YearReviewReads)? = null,
): YearReviewLoad {
    val (reads, retryReads) = rememberYearReviewReads(budgetId, mobileSession, counting, year, reader)
    val read = (reads.value as? LoadState.Ready)?.value
    val hidden = mobileSession.planning.hiddenPurchases(budgetId)
    val inputs =
        remember(counting, today, names, cardIds, read, hidden) {
            if (counting == null || read == null) null else YearReviewInputs(counting, today, names, cardIds, read, hidden)
        }
    val (load, retry) = produceLoadState(inputs, budgetId, year) { it.figures(year) }
    val failed = reads.value as? LoadState.Error
    return if (failed == null) YearReviewLoad(load.value, retry) else YearReviewLoad(failed, retryReads)
}

/** [year]'s [YearReviewReads], read again whenever [counting] changes, and a way to retry a failed read. */
@Composable
private fun rememberYearReviewReads(
    budgetId: String,
    mobileSession: TandemMobileSession,
    counting: AppCounting?,
    year: Int,
    reader: (suspend () -> YearReviewReads)?,
): Pair<State<LoadState<YearReviewReads>>, () -> Unit> {
    val repository = mobileSession.repository
    return rememberKeptRead(counting, budgetId, repository, year, mobileSession.databaseGeneration) {
        when {
            reader != null -> {
                reader()
            }

            repository == null || budgetId.isBlank() -> {
                YearReviewReads(emptySet(), emptyMap())
            }

            else -> {
                YearReviewReads(
                    repository.scheduledTransactionIds(budgetId, "$year-01-01", "$year-12-31"),
                    repository.budgetedByMonth(budgetId, year),
                )
            }
        }
    }
}

/**
 * [read], off the main thread, once [version] is there and again each time it changes. The last value stays until the
 * next one is ready, also when reading it fails; only a change of [keys] starts over.
 */
@Composable
internal fun <T : Any> rememberKeptRead(
    version: Any?,
    vararg keys: Any?,
    read: suspend () -> T,
): Pair<State<LoadState<T>>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    val result = remember(*keys) { mutableStateOf<LoadState<T>>(LoadState.Loading) }
    val latestVersion = rememberUpdatedState(version)
    val latestRead = rememberUpdatedState(read)
    LaunchedEffect(attempt, *keys) {
        snapshotFlow { latestVersion.value }
            .filterNotNull()
            .conflate()
            .collect {
                withContext(Dispatchers.Default) { expectedResult { latestRead.value() } }
                    .onSuccess { result.value = LoadState.Ready(it) }
                    .onFailure { if (result.value !is LoadState.Ready) result.value = LoadState.Error(it) }
            }
    }
    return result to { attempt += 1 }
}
