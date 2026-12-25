package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.design.feedback.LoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** [compute] for each value, one at a time and always to the end; values arriving meanwhile wait as the newest one, so a steady stream never starves it. */
internal fun <T, R> Flow<T>.landingEach(compute: (T) -> R): Flow<R> = conflate().map(compute)

/**
 * [compute] over the newest [data], off the main thread, each run finishing before the next starts, so a sync that keeps
 * changing [data] never leaves the result stale. A change in [keys], the user's choices, drops the old result for [initial] and starts over,
 * and so does [data] becoming null. An expected failure becomes [onError]'s result for that value only.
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
            .landingEach { given -> given?.let { expectedResult { compute(it) }.getOrElse(onError) } ?: initial }
            .flowOn(Dispatchers.Default)
            .collect { value = it }
    }
}

/** [produceLanding] as a load state: loading until the first result, an error with a way to [retry] it, and the figures once worked out. */
@Composable
internal fun <S : Any, R : Any> produceLoadState(
    data: S?,
    vararg keys: Any?,
    compute: (S) -> R,
): Pair<State<LoadState<R>>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    val load =
        produceLanding<S, LoadState<R>>(LoadState.Loading, data, { LoadState.Error(it) }, attempt, *keys) { LoadState.Ready(compute(it)) }
    return load to { attempt += 1 }
}

/** [compute] over each newest value of this state once it is not null, as [landingEach], with an expected failure as that value's result, so the next value is still computed. */
internal fun <S : Any, T> State<S?>.landingResults(compute: (S) -> T): Flow<Result<T>> =
    snapshotFlow { value }
        .filterNotNull()
        .landingEach { expectedResult { compute(it) } }
        .flowOn(Dispatchers.Default)

/** What [produceCardResults] holds: each card's result, the cards whose computation failed, and a way to try them again. */
internal class CardResults<T>(
    val values: Map<String, T> = emptyMap(),
    val failed: Set<String> = emptySet(),
    val retry: () -> Unit = {},
) {
    /** Each failed card's way to try again. */
    fun failures(): Map<String, () -> Unit> = failed.associateWith { retry }
}

private class CardMemory {
    var under: Map<String, Any?> = emptyMap()
}

/**
 * [compute] of [data] for each card in [cards], whose values are what each card's result depends on, as [produceLanding].
 * A card whose value is unchanged keeps its result while the others are worked out again; a changed or new card has no
 * result until its own lands. A card whose computation fails is listed as failed and the others are not affected.
 */
@Composable
internal fun <S : Any, T> produceCardResults(
    data: S?,
    cards: Map<String, Any?>,
    compute: (S, String) -> T,
): State<CardResults<T>> {
    val latest = rememberUpdatedState(data)
    val memory = remember { CardMemory() }
    var attempt by remember { mutableIntStateOf(0) }
    val retry = { attempt += 1 }
    return produceState(CardResults(), cards, attempt) {
        value = CardResults(value.values.filterKeys { it in cards && cards[it] == memory.under[it] }, emptySet(), retry)
        snapshotFlow { latest.value }
            .landingEach { given -> given?.let { worked(cards, retry) { id -> compute(it, id) } } ?: CardResults(retry = retry) }
            .flowOn(Dispatchers.Default)
            .collect {
                memory.under = if (latest.value == null) emptyMap() else cards
                value = it
            }
    }
}

private fun <T> worked(
    cards: Map<String, Any?>,
    retry: () -> Unit,
    compute: (String) -> T,
): CardResults<T> {
    val done = cards.keys.associateWith { id -> expectedResult { compute(id) } }
    val values = done.filterValues { it.isSuccess }.mapValues { it.value.getOrThrow() }
    return CardResults(values, done.filterValues { it.isFailure }.keys, retry)
}
