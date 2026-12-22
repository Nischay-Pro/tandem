package app.tandemforactual.android.watch

import android.database.sqlite.SQLiteException
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.link.SummaryAnswer
import java.io.IOException
import java.security.KeyStoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneFailuresTest {
    private val store = WatchLinkStore(MemorySecrets(), { 0L }, { "Watch $it" }, Dispatchers.Unconfined)
    private val link = BluetoothWatchLink {}

    private fun handler(add: () -> Nothing) = BluetoothLinkHandler(link, store, refresh = {}, add = { add() }, unlinked = {}, paired = {})

    @Test
    fun platformFailuresBecomeIllegalState() {
        listOf(SQLiteException("disk I/O"), KeyStoreException("locked"), SecurityException("no grant"), IllegalArgumentException("bad"))
            .forEach { failure ->
                val error = assertThrows(IllegalStateException::class.java) { phoneFailures { throw failure } }

                assertSame(failure, error.cause)
            }
    }

    @Test
    fun containedFailuresPassThrough() {
        listOf(IOException("closed"), IllegalStateException("stopped"), CancellationException("timed out")).forEach { failure ->
            assertSame(failure, assertThrows(failure.javaClass) { phoneFailures { throw failure } })
        }
    }

    @Test
    fun aDatabaseFailureInAQuickAddEndsOnlyThatConnection() {
        val failure = SQLiteException("database is locked")

        val error =
            assertThrows(IllegalStateException::class.java) {
                runBlocking { handler { throw failure }.quickAdd(WatchQuickAdd("entry-1", -1_250, createdAtEpochMs = 0)) }
            }

        assertSame(failure, error.cause)
    }

    @Test
    fun noSummaryToShareLetsTheWatchKeepWhatItShows() {
        assertSame(SummaryAnswer.Keep, runBlocking { handler { error("unused") }.summary() })
    }
}
