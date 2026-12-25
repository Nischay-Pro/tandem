package app.tandemforactual.ui.core.session.activity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.ensureSearchTextCurrent
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Fills in what search reads of each transaction's notes once after an upgrade, in the background after a budget opens.
 * A search waits for it with [await]; one stopped by closing the budget or the app runs again on the next open.
 */
internal class ActivitySearchPreparation(
    private val host: SessionHost,
) {
    var isPreparing by mutableStateOf(false)
        private set

    /** How many rows the pass has read, for a progress figure. */
    var done by mutableStateOf(0)
        private set

    private var job: Job? = null

    /** Starts the pass unless one is running. */
    fun start() {
        if (job?.isActive == true) return
        val repository = host.repository ?: return
        job =
            host.sessionScope.launch {
                isPreparing = true
                done = 0
                try {
                    recoverExpected({ repository.ensureSearchTextCurrent(onProgress = { done = it }) }) { }
                } finally {
                    isPreparing = false
                }
            }
    }

    /** Returns once the pass has finished, started or not. */
    suspend fun await() {
        start()
        job?.join()
    }

    fun cancel() {
        job?.cancel()
        job = null
        isPreparing = false
        done = 0
    }
}
