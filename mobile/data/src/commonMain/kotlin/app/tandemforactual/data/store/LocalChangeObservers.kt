package app.tandemforactual.data.store

import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_CHANGE_WAIT_MS = 2_000L

/**
 * One signal now and one after each burst of writes to the stored records, without reading any record. The records of
 * every budget share one table, so a write to another budget may signal too. A burst that never pauses still signals
 * every couple of seconds.
 */
fun LocalBudgetRepository.observeRecordChanges(budgetId: String): Flow<Unit> =
    database.budgetRecordDao().observeRecordCount(budgetId).settled(STABLE_AFTER_MS, MAX_CHANGE_WAIT_MS)

/** One [Unit] once [quietMs] pass without a value, or [maxWaitMs] after the first value of a burst if it keeps going. */
internal fun <T> Flow<T>.settled(
    quietMs: Long,
    maxWaitMs: Long,
): Flow<Unit> =
    flow {
        coroutineScope {
            val changes = buffer(Channel.CONFLATED).produceIn(this)
            changes.consumeEach {
                val first = TimeSource.Monotonic.markNow()
                var burst = true
                while (burst) {
                    val wait = minOf(quietMs, maxWaitMs - first.elapsedNow().inWholeMilliseconds).coerceAtLeast(0L)
                    burst = withTimeoutOrNull(wait) { changes.receiveCatching() }?.isSuccess == true
                }
                emit(Unit)
            }
        }
    }.flowOn(Dispatchers.Default)
