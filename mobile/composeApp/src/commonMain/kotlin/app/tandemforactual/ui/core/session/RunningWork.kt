package app.tandemforactual.ui.core.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/**
 * Work of several steps under way. It goes on after its page is left, so the mark lives in the session: a page opened
 * again has to see it, or it would start the same work a second time.
 */
internal class RunningWork {
    private val running = MutableStateFlow(emptySet<String>())
    val keys = running.asStateFlow()

    /** Runs [work] unless the work of [key] is already under way, which answers null. */
    suspend fun <T> once(
        key: String,
        work: suspend () -> T,
    ): T? {
        if (key in running.getAndUpdate { it + key }) return null
        return try {
            work()
        } finally {
            running.update { it - key }
        }
    }

    suspend fun awaitEnd(key: String) {
        running.first { key !in it }
    }
}

internal const val IMPORT_WORK = "import"

internal fun scheduleAddingWork(budgetId: String): String = "schedules:$budgetId"

internal fun orderConfirmingWork(budgetId: String): String = "orders:$budgetId"

internal fun taggingWork(
    budgetId: String,
    billId: String,
): String = "tagging:$budgetId:$billId"
