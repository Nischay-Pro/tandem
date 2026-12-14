package app.tandemforactual.ui.core.session

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Marks work that holds [TandemMobileSession.synchronizationMutex], so storage changes made inside it don't wait on it. */
internal class SynchronizationLockHeld(
    val lock: Mutex,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<SynchronizationLockHeld>
}

/** Runs [block] holding the sync lock, or straight away when this coroutine already holds it. */
internal suspend fun <T> TandemMobileSession.withSynchronizationLock(block: suspend () -> T): T =
    if (currentCoroutineContext()[SynchronizationLockHeld]?.lock === synchronizationMutex) {
        block()
    } else {
        synchronizationMutex.withLock { withContext(SynchronizationLockHeld(synchronizationMutex)) { block() } }
    }
