package app.tandemforactual.ui.core.platform

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The background syncs under way in this process, each with the backup it makes afterwards. */
internal object IosRunningSyncs {
    private val jobs = MutableStateFlow<Set<Job>>(emptySet())

    fun add(job: Job) {
        jobs.update { it + job }
        job.invokeOnCompletion { jobs.update { it - job } }
    }

    fun cancelAll() = jobs.value.forEach { it.cancel() }
}
