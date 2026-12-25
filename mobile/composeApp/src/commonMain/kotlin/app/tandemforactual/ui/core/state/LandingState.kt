package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** [compute] for each value, one at a time and always to the end; values arriving meanwhile wait as the newest one, so a steady stream never starves it. */
internal fun <T, R> Flow<T>.landingEach(compute: (T) -> R): Flow<R> = conflate().map(compute)

/**
 * [compute] over the newest [data], off the main thread, each run finishing before the next starts, so a sync that keeps
 * changing [data] never leaves the result stale. A change in [keys], the user's choices, drops the old result for [initial] and starts over.
 */
@Composable
internal fun <S : Any, R> produceLanding(
    initial: R,
    data: S?,
    onError: (Throwable) -> R,
    vararg keys: Any?,
    compute: (S) -> R,
): State<R> {
    val latest = rememberUpdatedState(data)
    return produceState(initial, *keys) {
        value = initial
        snapshotFlow { latest.value }
            .filterNotNull()
            .landingEach(compute)
            .flowOn(Dispatchers.Default)
            .catch { emit(onError(it)) }
            .collect { value = it }
    }
}

/** [compute] over each newest value of this state once it is not null, as [landingEach], with a failure as the result instead of a throw. */
internal fun <S : Any, T> State<S?>.landingResults(compute: (S) -> T): Flow<Result<T>> =
    snapshotFlow { value }
        .filterNotNull()
        .landingEach { Result.success(compute(it)) }
        .catch { emit(Result.failure(it)) }
        .flowOn(Dispatchers.Default)
