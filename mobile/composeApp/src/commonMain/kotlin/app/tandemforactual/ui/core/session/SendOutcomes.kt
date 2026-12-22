package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.InvalidLocalWriteException
import kotlinx.coroutines.sync.withLock

/**
 * Runs [record], which stores how a send ended. A change that stopped being sent meanwhile, because its budget was
 * downloaded again or removed, keeps the state it was given then.
 */
internal suspend fun recordWhileSending(record: suspend () -> Unit) {
    try {
        record()
    } catch (_: InvalidLocalWriteException) {
        return
    } catch (_: NoSuchElementException) {
        return
    }
}

/** Runs [block] once no budget or schedule change is being sent, and keeps any from being sent until it ends. */
internal suspend fun <T> TandemMobileSession.withNothingSending(block: suspend () -> T): T =
    budgetQueue.sendMutex.withLock {
        schedules.sendMutex.withLock { block() }
    }
