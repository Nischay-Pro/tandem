package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import app.tandemforactual.watch.WatchCodec
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.wear.FIRST_RETRY_MS
import app.tandemforactual.wear.FIRST_SUMMARY_RETRIES
import app.tandemforactual.wear.FIRST_SUMMARY_RETRY_MS
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.LostEntries
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.data.WatchStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WatchLinkTest {
    private val context = RuntimeEnvironment.getApplication()
    private var now = 1_000_000L

    /** Planned pulls never run here, so only the test talks to the phone. */
    @Before
    fun clean() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor {}.build())
        WatchStore.load(context).restoreFrom(context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE))
        WatchStore.unlinked()
        WatchStore.isConnected = false
    }

    private fun TestPhone.linkHere() {
        WatchLink.environment = environment(context) { now }
    }

    @Test
    fun aScannedQrCodeLinksTheWatchAndThePullBringsTheSummary() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }

            val credentials = phone.pairWatch(context)
            now += 5_000
            val answered = WatchLink.pull(context, force = true)

            assertTrue(answered)
            assertEquals(LinkStatus.LINKED, WatchStore.linkStatus.value)
            assertEquals("Home", WatchStore.summary.value?.budgetName)
            assertEquals(now, WatchStore.lastContactAt.value)
            assertNotNull(WatchStore.summaryTag)
            assertTrue(phone.keys.containsKey(credentials.linkId))
        }

    @Test
    fun aTypedCodeLinksTheWatch() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }

            phone.pairWatch(context, PairingMethod.TYPED_CODE)

            assertEquals(LinkStatus.LINKED, WatchStore.linkStatus.value)
            assertNotNull(WatchLink.environment.keys(context).credentials())
        }

    @Test
    fun quickAddsGoOutOnThePullsConnection() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            phone.pairWatch(context)
            val opened = phone.opened.get()
            WatchStore.updateQueue { it.enqueue(WatchQuickAdd("entry-1", -1_250, null, null, now)) }

            WatchLink.pull(context, force = true)

            assertEquals(listOf("entry-1"), phone.added)
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
            assertEquals(opened + 1, phone.opened.get())
        }

    @Test
    fun anUnknownLinkAnswerKeepsTheCredentialsAndAsksToLinkAgain() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)
            phone.keys.clear()

            assertFalse(WatchLink.pull(context, force = true))

            assertEquals(LinkStatus.LINK_AGAIN, WatchStore.linkStatus.value)
            assertEquals(
                credentials.linkId,
                WatchLink.environment
                    .keys(context)
                    .credentials()
                    ?.linkId,
            )
        }

    @Test
    fun aPhoneWithoutItsSummaryYetLeavesTheWatchAsItWasAndIsNotAskedAgainAtOnce() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)
            WatchLink.pull(context, force = true)
            val contact = WatchStore.lastContactAt.value
            phone.summaryMissing = true
            now += 60_000

            assertFalse(WatchLink.pull(context, force = true))
            val opened = phone.opened.get()
            assertFalse(WatchLink.pull(context))

            assertEquals(opened, phone.opened.get())
            assertEquals("Home", WatchStore.summary.value?.budgetName)
            assertEquals(contact, WatchStore.lastContactAt.value)
            assertEquals(LinkStatus.LINKED, WatchStore.linkStatus.value)
            assertEquals(
                credentials.linkId,
                WatchLink.environment
                    .keys(context)
                    .credentials()
                    ?.linkId,
            )
        }

    @Test
    fun aPhoneThatUnlinksTheWatchOverTheLinkClearsEverything() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)
            backgroundScope.launch { WatchLink.stayConnected(context) }
            WatchStore.connected.first { it }
            assertEquals("Home", WatchStore.summary.first { it != null }?.budgetName)

            phone.keys.clear()
            phone.server.unlinked(credentials.linkId)
            WatchStore.linkStatus.first { it == LinkStatus.UNLINKED }

            assertNull(WatchStore.summary.value)
            assertNull(WatchLink.environment.keys(context).credentials())
        }

    @Test
    fun aWatchThePhoneUnlinkedWhileAwayForgetsTheLinkAndItsQueueWhenItNextConnects() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)
            phone.unlinking += credentials.linkId
            WatchStore.updateQueue { it.enqueue(WatchQuickAdd("entry-1", -1_250, null, null, now)) }

            assertFalse(WatchLink.pull(context, force = true))
            testScheduler.runCurrent()

            assertEquals(LinkStatus.UNLINKED, WatchStore.linkStatus.value)
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
            assertTrue(phone.added.isEmpty())
            assertEquals(listOf(credentials.linkId), phone.unlinked)
            assertNull(WatchLink.environment.keys(context).credentials())
        }

    @Test
    fun anEntryConfirmedAfterTheUnlinkNeverReachesAnotherBudgetLinkedLater() =
        runTest {
            val first = TestPhone(this).apply { linkHere() }
            first.pairWatch(context)
            WatchStore.unlinked()

            assertEquals(QuickAddDelivery.UNLINKED, QuickAdds.add(context, -1_250, "category-of-a", null, "budget-a"))
            val second = TestPhone(this).apply { linkHere() }
            second.pairWatch(context)
            WatchLink.pull(context, force = true)

            assertTrue(second.added.isEmpty())
            assertTrue(first.added.isEmpty())
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
        }

    @Test
    fun anEntryWaitingWhenTheWatchIsUnlinkedIsNeverSentToAnotherBudgetAndTheNoticeShows() =
        runTest {
            val first = TestPhone(this).apply { linkHere() }
            first.pairWatch(context)
            WatchStore.updateQueue { it.enqueue(WatchQuickAdd("entry-a", -1_250, "category-of-a", null, now)) }
            WatchStore.unlinked()

            val second = TestPhone(this).apply { linkHere() }
            second.pairWatch(context)
            WatchLink.pull(context, force = true)

            assertTrue(second.added.isEmpty())
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
            assertEquals(LostEntries(1, maybeSent = false), WatchStore.unlinkLosses.lost.value)
        }

    @Test
    fun aNewLinkRetriesQuicklyUntilItsFirstSummaryArrives() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            phone.summaryMissing = true
            phone.pairWatch(context)
            val linkedAt = testScheduler.currentTime
            backgroundScope.launch { WatchLink.stayConnected(context) }
            WatchStore.connected.first { it }
            WatchStore.connected.first { !it }
            phone.summaryMissing = false

            assertEquals("Home", WatchStore.summary.first { it != null }?.budgetName)
            assertEquals(FIRST_SUMMARY_RETRY_MS, testScheduler.currentTime - linkedAt)
        }

    @Test
    fun linkingAgainCutsShortTheWaitAfterAFailure() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            phone.pairWatch(context)
            backgroundScope.launch { WatchLink.stayConnected(context) }
            WatchStore.summary.first { it != null }
            phone.summaryMissing = true
            phone.server.summaryChanged()
            WatchStore.connected.first { !it }
            phone.summaryMissing = false
            val failedAt = testScheduler.currentTime

            phone.pairWatch(context)

            assertEquals("Home", WatchStore.summary.first { it != null }?.budgetName)
            assertTrue(testScheduler.currentTime - failedAt < FIRST_RETRY_MS)
        }

    @Test
    fun unlinkingOnTheWatchTellsThePhone() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)

            assertTrue(WatchLink.unlink(context))

            assertEquals(listOf(credentials.linkId), phone.unlinked)
            assertEquals(LinkStatus.UNLINKED, WatchStore.linkStatus.value)
            assertNull(WatchLink.environment.keys(context).credentials())
        }

    @Test
    fun unlinkingFinishesEvenWhenTheScreenIsLeft() =
        runTest {
            val phone = TestPhone(this).apply { linkHere() }
            val credentials = phone.pairWatch(context)

            val screen = launch(start = CoroutineStart.UNDISPATCHED) { WatchLink.unlink(context) }
            screen.cancel()
            screen.join()

            assertEquals(listOf(credentials.linkId), phone.unlinked)
            assertEquals(LinkStatus.UNLINKED, WatchStore.linkStatus.value)
            assertNull(WatchLink.environment.keys(context).credentials())
        }

    @Test
    fun everyBondedPhoneGetsTheFirstTurnAcrossRestarts() {
        val preferences = context.getSharedPreferences("turns", Context.MODE_PRIVATE)
        val phones = listOf("a", "b", "c")

        val firsts = List(phones.size + 1) { attemptOrder(null, phones, WatchLinkStore(preferences, PlainWrapper()).takeTurn()).first() }

        assertEquals(listOf("a", "b", "c", "a"), firsts)
    }

    @Test
    fun theWatchKeepsASummaryOnlyWhileLinked() {
        val bytes = WatchCodec.encode(summaryNamed("Home"))

        assertFalse(WatchStore.saveSummary(bytes))
        assertNull(WatchStore.summary.value)

        WatchStore.linked(now)
        assertTrue(WatchStore.saveSummary(bytes))
        WatchStore.unlinked()
        assertNull(WatchStore.summary.value)
        assertTrue(
            WatchStore.queue.value.items
                .isEmpty(),
        )
    }

    @Test
    fun failedAttemptsWaitLongerEachTimeUpToAQuarterHour() {
        assertEquals(0L, retryDelayMs(0))
        assertEquals(15_000L, retryDelayMs(1))
        assertEquals(60_000L, retryDelayMs(3))
        assertEquals(15 * 60_000L, retryDelayMs(20))
        assertEquals(0L, connectDelayMs(0, firstSummaryDue = true))
        assertEquals(FIRST_SUMMARY_RETRY_MS, connectDelayMs(FIRST_SUMMARY_RETRIES, firstSummaryDue = true))
        assertEquals(retryDelayMs(FIRST_SUMMARY_RETRIES + 1), connectDelayMs(FIRST_SUMMARY_RETRIES + 1, firstSummaryDue = true))
        assertEquals(FIRST_RETRY_MS, connectDelayMs(1, firstSummaryDue = false))
    }
}
