package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.store.BudgetsErasedException
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.PLANNING_STOP_MILLIS
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** One planning exchange at a time in this process, so the app and background sync never interleave. */
internal val planningExchangeLock = Mutex()

/** Runs [work] as the only exchange, unless every budget was erased after this [began], which also ends it part way. */
internal suspend fun <T> exchangingAlone(
    began: Int,
    work: suspend () -> T,
): T =
    planningExchangeLock.withLock {
        stopIfErasedSince(began)
        endedByErase(began, work)
    }

/** Runs [work] until every budget is erased after this [began]; then it fails with [BudgetsErasedException]. */
internal suspend fun <T> endedByErase(
    began: Int,
    work: suspend () -> T,
): T =
    coroutineScope {
        val exchange = this
        val erased =
            launch {
                budgetErasures.first { it != began }
                exchange.cancel(BudgetsErasedException())
            }
        try {
            work()
        } finally {
            erased.cancel()
        }
    }

/**
 * Runs [work] while nothing is exchanged, telling it whether that's certain. A folder that never answers and can't be
 * interrupted is waited for only a while.
 */
internal suspend fun <T> withoutExchanging(work: suspend (certain: Boolean) -> T): T {
    var held = false
    return try {
        withTimeoutOrNull(PLANNING_STOP_MILLIS) {
            planningExchangeLock.lock()
            held = true
        }
        work(held)
    } finally {
        if (held) planningExchangeLock.unlock()
    }
}
