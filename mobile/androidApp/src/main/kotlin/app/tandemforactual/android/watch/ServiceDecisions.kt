package app.tandemforactual.android.watch

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs decisions to start or stop a service one at a time on [context], each reading what it needs and acting before the
 * next one reads, so a decision taken on stale facts can never act after a later one.
 */
internal class ServiceDecisions(
    private val context: CoroutineContext,
) {
    private val turn = Mutex()
    private var pending: CompletableJob = SupervisorJob()

    /** Runs [decision] after [afterMs], once no other decision is running. */
    fun decide(
        afterMs: Long = 0,
        decision: suspend () -> Unit,
    ) {
        val parent = synchronized(this) { pending }
        CoroutineScope(context + parent).launch {
            delay(afterMs)
            turn.withLock { decision() }
        }
    }

    /** Drops every decision still waiting or running. */
    fun cancelPending() {
        synchronized(this) {
            pending.cancel()
            pending = SupervisorJob()
        }
    }
}
