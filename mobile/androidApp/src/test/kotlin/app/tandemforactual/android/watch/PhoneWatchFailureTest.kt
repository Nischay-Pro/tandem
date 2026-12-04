package app.tandemforactual.android.watch

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhoneWatchFailureTest {
    private val entry = WatchQuickAdd("entry-1", -1_250, createdAtEpochMs = 0)
    private val failed = "Tandem couldn’t add it."

    @Test
    fun anUnexpectedFailureIsRefusedInsteadOfCrashing() {
        val result = runBlocking { refusedOnFailure(entry, failed) { error("database is locked") } }

        assertEquals(WatchQuickAddResult("entry-1", WatchQuickAddStatus.REFUSED, failed), result)
    }

    @Test
    fun anAnswerPassesThrough() {
        val added = WatchQuickAddResult("entry-1", WatchQuickAddStatus.ADDED, "Added")

        assertEquals(added, runBlocking { refusedOnFailure(entry, failed) { added } })
    }

    @Test
    fun cancellationStillStopsTheCall() {
        assertThrows(CancellationException::class.java) {
            runBlocking { refusedOnFailure(entry, failed) { throw CancellationException("timed out") } }
        }
    }
}
