package app.tandemforactual.ui.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SubmitOnceTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> })

    @Test
    fun aSecondTapWhileSavingOrLeavingIsIgnored() {
        val saving = CompletableDeferred<Unit>()
        val submit = SubmitOnce(scope)
        var runs = 0
        submit.launch {
            runs += 1
            saving.await()
        }
        submit.launch { runs += 1 }
        assertTrue(submit.running)
        saving.complete(Unit)
        submit.launch { runs += 1 }
        assertEquals(1, runs)
    }

    @Test
    fun aFailedSaveCanBeTriedAgain() {
        val submit = SubmitOnce(scope)
        submit.launch { error("Server unreachable") }
        assertFalse(submit.running)
        var runs = 0
        submit.launch { runs += 1 }
        assertEquals(1, runs)
    }

    @Test
    fun anAttemptIgnoresTapsOnlyWhileItRuns() {
        val saving = CompletableDeferred<Unit>()
        val submit = SubmitOnce(scope)
        var runs = 0
        submit.attempt {
            runs += 1
            saving.await()
        }
        submit.attempt { runs += 1 }
        assertTrue(submit.running)
        saving.complete(Unit)
        assertFalse(submit.running)
        submit.attempt { runs += 1 }
        assertEquals(2, runs)
    }

    @Test
    fun aFailedAttemptCanBeTriedAgain() {
        val submit = SubmitOnce(scope)
        submit.attempt { error("Server unreachable") }
        assertFalse(submit.running)
    }
}
