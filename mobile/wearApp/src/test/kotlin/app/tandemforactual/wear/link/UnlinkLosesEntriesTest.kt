package app.tandemforactual.wear.link

import android.content.Context
import app.tandemforactual.watch.QuickAddQueue
import app.tandemforactual.watch.WatchCodec
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.STORE_LINK_STATUS
import app.tandemforactual.wear.STORE_LOST_COUNT
import app.tandemforactual.wear.STORE_QUEUE
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.LostEntries
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.data.enqueueIfLinked
import app.tandemforactual.wear.data.markSent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UnlinkLosesEntriesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val store get() = WatchStore.load(context)
    private val own = context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE)

    private fun entry(id: String) = WatchQuickAdd(id, -500, null, null, 0)

    @Before
    fun clean() {
        store.restoreFrom(own)
        store.linked(1_000L)
        store.unlinkLosses.dismiss()
        store.updateQueue { it.copy(items = emptyList()) }
    }

    @Test
    fun waitingEntriesClearedByAnUnlinkAreCountedUntilDismissed() {
        store.updateQueue { it.enqueue(entry("a")).enqueue(entry("b")) }

        store.unlinked()

        assertEquals(LostEntries(2, maybeSent = false), store.unlinkLosses.lost.value)
        assertEquals(2, context.getSharedPreferences(STORE_FILE, 0).getInt(STORE_LOST_COUNT, 0))
        store.unlinkLosses.dismiss()
        assertNull(store.unlinkLosses.lost.value)
        assertEquals(0, context.getSharedPreferences(STORE_FILE, 0).getInt(STORE_LOST_COUNT, 0))
    }

    @Test
    fun anEntryThatWasSentOnceMayHaveReachedThePhone() {
        store.updateQueue { it.enqueue(entry("a")).sent("a", 5_000L) }

        store.unlinked()

        assertEquals(LostEntries(1, maybeSent = true), store.unlinkLosses.lost.value)
    }

    @Test
    fun nothingWaitingMeansNoNotice() {
        store.unlinked()

        assertNull(store.unlinkLosses.lost.value)
    }

    @Test
    fun nothingIsQueuedOnceTheLinkIsGoneAndTheCheckAndTheQueueingAreOneStep() {
        store.unlinked()

        assertNull(store.enqueueIfLinked(entry("a")))
        assertTrue(
            store.queue.value.items
                .isEmpty(),
        )
        store.linked(1_000L)
        assertEquals(1, store.enqueueIfLinked(entry("b"))?.items?.size)
    }

    @Test
    fun anEntryCannotLeaveOnceTheLinkIsGoneAndOneAlreadyOutMayHaveBeenAdded() {
        store.updateQueue { it.enqueue(entry("a")).enqueue(entry("b")) }
        assertTrue(store.markSent("a", 5_000L))

        store.unlinked()

        assertFalse(store.markSent("b", 6_000L))
        assertEquals(LostEntries(2, maybeSent = true), store.unlinkLosses.lost.value)
    }

    @Test
    fun entriesLeftFromAnEarlierLinkAreCountedAndNeverCarriedToANewOne() {
        store.updateQueue { it.enqueue(entry("a")) }
        store.linkAgain()

        store.linked(2_000L)

        assertTrue(
            store.queue.value.items
                .isEmpty(),
        )
        assertEquals(LostEntries(1, maybeSent = false), store.unlinkLosses.lost.value)
        assertEquals(LinkStatus.LINKED, store.linkStatus.value)
    }

    @Test
    fun aRestartAfterAnInterruptedUnlinkCountsTheOldQueueAndStartsEmpty() {
        val kept = context.getSharedPreferences("interrupted-unlink", Context.MODE_PRIVATE)
        kept
            .edit()
            .putString(STORE_LINK_STATUS, LinkStatus.UNLINKED.name)
            .putString(STORE_QUEUE, WatchCodec.encodeQueue(QuickAddQueue().enqueue(entry("a")).sent("a", 5L).items))
            .commit()

        try {
            store.restoreFrom(kept)

            assertTrue(
                store.queue.value.items
                    .isEmpty(),
            )
            assertEquals(LostEntries(1, maybeSent = true), store.unlinkLosses.lost.value)
            assertEquals(1, kept.getInt(STORE_LOST_COUNT, 0))
            assertEquals(emptyList<Any>(), WatchCodec.decodeQueue(kept.getString(STORE_QUEUE, null)))
        } finally {
            store.restoreFrom(own)
        }
    }

    @Test
    fun dismissingWaitsForAChangeThatIsBeingWritten() {
        store.updateQueue { it.enqueue(entry("a")) }
        val finished = CountDownLatch(1)
        synchronized(store) {
            thread { store.unlinkLosses.dismiss().also { finished.countDown() } }
            assertFalse(finished.await(300, TimeUnit.MILLISECONDS))
            store.unlinked()
        }

        assertTrue(finished.await(5, TimeUnit.SECONDS))
        assertNull(store.unlinkLosses.lost.value)
        assertEquals(0, own.getInt(STORE_LOST_COUNT, 0))
    }
}
